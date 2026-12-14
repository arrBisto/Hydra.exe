package com.example.ui.screens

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BrainUdsStatus
import com.example.core.CloudProvider
import com.example.core.HydraSettings
import com.example.core.InstalledVoiceOption
import com.example.core.ProviderKeyStatus
import com.example.core.ScannedModel
import com.example.data.db.VaultEntryEntity
import com.example.data.db.WaterfallNodeEntity
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentMagenta
import com.example.ui.theme.AccentSilver
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private enum class SettingsTab(val label: String) {
    ALL("All"),
    VOICE("Voice & TTS"),
    AI_SPEED("AI & Speed"),
    AVATAR("Avatar"),
    VAULT("Vault & UDS"),
    SYSTEM("System")
}

@Composable
fun SettingsScreen(
    settings: HydraSettings,
    scannedModels: List<ScannedModel>,
    isScanningModels: Boolean,
    vaultEntries: List<VaultEntryEntity>,
    waterfallNodes: List<WaterfallNodeEntity>,
    onHomeClick: () -> Unit,
    onUpdateSettings: ((HydraSettings) -> HydraSettings) -> Unit,
    onToggleTelemetryService: (Boolean) -> Unit,
    onScanModelFolder: (Uri) -> Unit,
    onRescanModels: () -> Unit,
    onAssignModelSlot: (String, String) -> Unit,
    onAddVaultSecret: (String, String, String) -> Unit,
    onCopyVaultHandle: (String) -> Unit,
    onDeleteVaultSecret: (String) -> Unit,
    onCycleWaterfallStatus: (WaterfallNodeEntity) -> Unit,
    onReplayWizard: () -> Unit,
    onBuildBrainpack: suspend () -> String,
    onImportBrainpack: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    udsStatus: BrainUdsStatus? = null,
    onProbeBrainUds: () -> Unit = {},
    providerStatuses: List<ProviderKeyStatus> = emptyList(),
    isCheckingKeys: Boolean = false,
    onCheckVaultKeys: () -> Unit = {},
    availableVoices: List<InstalledVoiceOption> = emptyList(),
    activeTtsLabel: String = "Device Neural",
    onPreviewVoice: () -> Unit = {},
    onResetDefaults: () -> Unit = {}
) {
    BackHandler(onBack = onHomeClick)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showVaultDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(SettingsTab.ALL) }
    var socketDraft by remember(settings.udsSocketName) { mutableStateOf(settings.udsSocketName) }
    var elevenVoiceDraft by remember(settings.elevenLabsVoiceId) { mutableStateOf(settings.elevenLabsVoiceId) }

    val totalTokens = waterfallNodes.sumOf { it.tokensUsed }
    val voices = listOf("af_bella", "af_sarah", "am_adam", "bf_emma")
    val reasoningModes = listOf("Fast", "Deep Think", "Agentic")

    fun show(tab: SettingsTab): Boolean = selectedTab == SettingsTab.ALL || selectedTab == tab

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) onScanModelFolder(uri)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val json = onBuildBrainpack()
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                onShowMessage("Exported hydra.brainpack.json (secrets excluded)")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                if (!text.isNullOrBlank()) onImportBrainpack(text)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        WorkspaceTopBar(
            title = "Settings",
            subtitle = "Voice • Speed • Avatar • Vault • Hardware",
            accent = AccentSilver,
            onHomeClick = onHomeClick,
            trailing = {
                IconButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.testTag("settings_reset_defaults_icon")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = "Reset preferences to defaults", tint = AccentAmber)
                }
            }
        )

        // Sticky Top Unified Token & Active TTS Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledSurfaceElevated)
                .border(1.dp, OledBorder)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("UNIFIED TOKEN TRACKER", fontFamily = JetBrainsMono, fontSize = 9.sp, color = TextSecondary)
                Text(
                    "$totalTokens total tokens",
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AccentCyan
                )
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                MonoBadge(
                    "${waterfallNodes.count { it.status == "Active" }} ACTIVE • ${waterfallNodes.size} NODES",
                    AccentEmerald
                )
                Text(
                    "TTS: $activeTtsLabel",
                    fontFamily = JetBrainsMono,
                    fontSize = 9.sp,
                    color = AccentMagenta
                )
            }
        }

        // Category Filter Bar for fast navigation
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(OledBlack)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SettingsTab.entries.forEach { tab ->
                val active = selectedTab == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) AccentCyan.copy(alpha = 0.2f) else OledSurface)
                        .border(1.dp, if (active) AccentCyan else OledBorder, RoundedCornerShape(10.dp))
                        .clickable { selectedTab = tab }
                        .testTag("settings_tab_${tab.name.lowercase(Locale.US)}")
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = tab.label,
                        fontFamily = JetBrainsMono,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 11.sp,
                        color = if (active) AccentCyan else TextSecondary
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ================= VOICE & NEURAL TTS =================
            if (show(SettingsTab.VOICE)) {
                OledCard(borderColor = AccentMagenta.copy(alpha = 0.45f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Voice & Neural TTS Engine", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "Active: $activeTtsLabel • Add OPENAI_API_KEY or ELEVENLABS_API_KEY in Vault for ultra-natural streaming voices.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            OutlinedButton(
                                onClick = onPreviewVoice,
                                modifier = Modifier.testTag("settings_test_voice_button")
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = AccentMagenta, modifier = Modifier.size(16.dp))
                                Text(" Test", fontSize = 11.sp, color = AccentMagenta)
                            }
                        }

                        // Engine mode chips
                        ChipGroupRow(
                            title = "Speech Engine",
                            options = HydraSettings.ttsEngineOptions,
                            selected = settings.ttsEngineMode,
                            accent = AccentMagenta,
                            onSelect = { mode -> onUpdateSettings { it.copy(ttsEngineMode = mode) } }
                        )

                        SettingToggleRow(
                            title = "Live Sentence-by-Sentence Streaming",
                            description = "Starts speaking completed sentences while the AI is still writing (~<1s first voice on device TTS).",
                            checked = settings.ttsStreamingEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(ttsStreamingEnabled = v) } }
                        )

                        SettingToggleRow(
                            title = "Hands-Free Auto-Resume Listening",
                            description = "Automatically re-opens the mic after she finishes speaking in Avatar or Open-Talk mode.",
                            checked = settings.autoResumeListening,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoResumeListening = v) } }
                        )

                        // Speed & Pitch sliders
                        Column {
                            Text(
                                "Speech Speed: ${String.format(Locale.US, "%.2fx", settings.ttsSpeedScale)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Slider(
                                value = settings.ttsSpeedScale,
                                onValueChange = { v -> onUpdateSettings { it.copy(ttsSpeedScale = v) } },
                                valueRange = 0.75f..1.35f,
                                colors = SliderDefaults.colors(thumbColor = AccentMagenta, activeTrackColor = AccentMagenta)
                            )
                        }

                        Column {
                            Text(
                                "Device Voice Pitch: ${String.format(Locale.US, "%.2fx", settings.ttsPitchScale)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Slider(
                                value = settings.ttsPitchScale,
                                onValueChange = { v -> onUpdateSettings { it.copy(ttsPitchScale = v) } },
                                valueRange = 0.80f..1.25f,
                                colors = SliderDefaults.colors(thumbColor = AccentMagenta, activeTrackColor = AccentMagenta)
                            )
                        }

                        // Persona preset chips
                        ChipGroupRow(
                            title = "Voice Persona Profile",
                            options = voices,
                            selected = settings.activeVoiceProfile,
                            accent = AccentCyan,
                            onSelect = { voice -> onUpdateSettings { it.copy(activeVoiceProfile = voice) } }
                        )

                        // Installed Android neural voice selector
                        if (availableVoices.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Installed Android Voice", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val autoSelected = settings.androidVoiceName.isBlank()
                                    SelectChip("Auto (Best HD)", autoSelected, AccentEmerald) {
                                        onUpdateSettings { it.copy(androidVoiceName = "") }
                                    }
                                    availableVoices.forEach { v ->
                                        val isSel = settings.androidVoiceName == v.name
                                        SelectChip(v.label, isSel, AccentCyan) {
                                            onUpdateSettings { it.copy(androidVoiceName = v.name) }
                                        }
                                    }
                                }
                            }
                        }

                        // OpenAI TTS voice selector
                        ChipGroupRow(
                            title = "OpenAI TTS Voice (gpt-4o-mini-tts)",
                            options = HydraSettings.openAiVoices,
                            selected = settings.openAiTtsVoice,
                            accent = AccentAmber,
                            onSelect = { v -> onUpdateSettings { it.copy(openAiTtsVoice = v) } }
                        )

                        // ElevenLabs voice ID input
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("ElevenLabs Voice ID (eleven_flash_v2_5)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = elevenVoiceDraft,
                                    onValueChange = { elevenVoiceDraft = it },
                                    singleLine = true,
                                    placeholder = { Text("21m00Tcm4TlvDq8ikWAM", fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedButton(
                                    onClick = {
                                        onUpdateSettings { it.copy(elevenLabsVoiceId = elevenVoiceDraft.trim()) }
                                        onShowMessage("Saved ElevenLabs Voice ID")
                                    }
                                ) {
                                    Text("Save", fontSize = 11.sp, color = AccentMagenta)
                                }
                            }
                        }

                        // Open-Talk Sensitivity
                        Column {
                            Text(
                                "Open-Talk Mic Sensitivity: ${(settings.openTalkSensitivity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Slider(
                                value = settings.openTalkSensitivity,
                                onValueChange = { v -> onUpdateSettings { it.copy(openTalkSensitivity = v) } },
                                valueRange = 0.2f..1.0f,
                                colors = SliderDefaults.colors(thumbColor = AccentCyan, activeTrackColor = AccentCyan)
                            )
                        }
                    }
                }
            }

            // ================= AI PERFORMANCE & EFFICIENCY =================
            if (show(SettingsTab.AI_SPEED)) {
                OledCard(borderColor = AccentCyan.copy(alpha = 0.45f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("AI Speed, Token Budget & Efficiency", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

                        ChipGroupRow(
                            title = "Default Reasoning Mode",
                            options = reasoningModes,
                            selected = settings.reasoningMode,
                            accent = AccentCyan,
                            onSelect = { mode -> onUpdateSettings { it.copy(reasoningMode = mode) } }
                        )

                        Column {
                            Text(
                                "Streaming UI Throttle: ${settings.streamThrottleMs} ms",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                "Batches incoming tokens so Compose scrolls smoothly and saves battery (0 ms = instant per-token).",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Slider(
                                value = settings.streamThrottleMs.toFloat(),
                                onValueChange = { v -> onUpdateSettings { it.copy(streamThrottleMs = v.roundToInt()) } },
                                valueRange = 0f..150f,
                                colors = SliderDefaults.colors(thumbColor = AccentCyan, activeTrackColor = AccentCyan)
                            )
                        }

                        Column {
                            Text(
                                "Conversation History Limit: ${settings.historyMessageLimit} messages",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                "Fewer turns = faster responses and lower API usage.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Slider(
                                value = settings.historyMessageLimit.toFloat(),
                                onValueChange = { v -> onUpdateSettings { it.copy(historyMessageLimit = v.roundToInt()) } },
                                valueRange = 4f..20f,
                                steps = 15,
                                colors = SliderDefaults.colors(thumbColor = AccentEmerald, activeTrackColor = AccentEmerald)
                            )
                        }

                        SettingToggleRow(
                            title = "Trim Old Code Blocks in History",
                            description = "Replaces large fenced code snippets in older turns to cut prompt tokens & speed up replies.",
                            checked = settings.trimHistoryCodeBlocks,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(trimHistoryCodeBlocks = v) } }
                        )
                        SettingToggleRow(
                            title = "Auto-Inject BM25 RAG Context",
                            description = "Automatically retrieves matching Brain & Tool RAG entries into every prompt.",
                            checked = settings.ragAutoInjectEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(ragAutoInjectEnabled = v) } }
                        )
                        SettingToggleRow(
                            title = "Automatic Failover on Rate Limit / Timeout",
                            description = "Seamlessly switches to backup Gemini Flash-Lite or OpenRouter on transient 429/503 spikes.",
                            checked = settings.autoFailoverOnRateLimit,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoFailoverOnRateLimit = v) } }
                        )
                        SettingToggleRow(
                            title = "AI Terminal & App Tool Access",
                            description = "Lets the AI run safe sandbox terminal commands, save Brain notes, inspect telemetry, and switch screens for you.",
                            checked = settings.aiToolAccessEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(aiToolAccessEnabled = v) } }
                        )
                    }
                }
            }

            // ================= AVATAR & VISUAL CUSTOMIZATION =================
            if (show(SettingsTab.AVATAR)) {
                OledCard(borderColor = AccentEmerald.copy(alpha = 0.4f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Avatar & Display Customization", style = MaterialTheme.typography.titleMedium, color = TextPrimary)

                        ChipGroupRow(
                            title = "Default Fallback Hologram View",
                            options = listOf("Portrait", "Full Body"),
                            selected = settings.avatarFallbackStyle,
                            accent = AccentMagenta,
                            onSelect = { style -> onUpdateSettings { it.copy(avatarFallbackStyle = style) } }
                        )

                        Column {
                            Text(
                                "Lip-Sync Intensity: ${(settings.avatarLipSyncIntensity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Slider(
                                value = settings.avatarLipSyncIntensity,
                                onValueChange = { v -> onUpdateSettings { it.copy(avatarLipSyncIntensity = v) } },
                                valueRange = 0.5f..1.6f,
                                colors = SliderDefaults.colors(thumbColor = AccentMagenta, activeTrackColor = AccentMagenta)
                            )
                        }

                        Column {
                            Text(
                                "Subtitle & Chat Text Scale: ${(settings.chatFontScale * 100).roundToInt()}%",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Slider(
                                value = settings.chatFontScale,
                                onValueChange = { v -> onUpdateSettings { it.copy(chatFontScale = v) } },
                                valueRange = 0.85f..1.25f,
                                colors = SliderDefaults.colors(thumbColor = AccentCyan, activeTrackColor = AccentCyan)
                            )
                        }

                        SettingToggleRow(
                            title = "Holographic Scanlines",
                            description = "Draws subtle OLED-safe horizontal scanlines behind the avatar.",
                            checked = settings.avatarScanlinesEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(avatarScanlinesEnabled = v) } }
                        )
                        SettingToggleRow(
                            title = "Idle Breathing Motion",
                            description = "Gentle floating breath animation while she waits for your next prompt.",
                            checked = settings.avatarBreathingEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(avatarBreathingEnabled = v) } }
                        )
                        SettingToggleRow(
                            title = "Emerald Eye Glow Pulse",
                            description = "Adds a soft reactive glow to her eye while listening or speaking.",
                            checked = settings.avatarEyeGlowEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(avatarEyeGlowEnabled = v) } }
                        )
                        SettingToggleRow(
                            title = "Voice Equalizer Bars",
                            description = "Shows the compact live audio spectrum bar below the avatar.",
                            checked = settings.avatarShowEqualizer,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(avatarShowEqualizer = v) } }
                        )
                        SettingToggleRow(
                            title = "Reduce Motion (Battery Saver)",
                            description = "Freezes idle avatar animation frames when not speaking or listening.",
                            checked = settings.reduceMotionEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(reduceMotionEnabled = v) } }
                        )
                    }
                }
            }

            // ================= VAULT, CLOUD ROUTER & BRAIN UDS =================
            if (show(SettingsTab.VAULT)) {
                OledCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Key, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                                Text("Black Box API Vault", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                            }
                            OutlinedButton(
                                onClick = { showVaultDialog = true },
                                modifier = Modifier.testTag("vault_add_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Text(" Seal Key", fontSize = 11.sp)
                            }
                        }
                        Text(
                            "Secrets are encrypted on device with Android Keystore AES-256-GCM. Seal OPENAI_API_KEY or ELEVENLABS_API_KEY to unlock streaming Neural TTS too.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        if (vaultEntries.isEmpty()) {
                            Text("No sealed handles stored yet.", fontFamily = JetBrainsMono, fontSize = 11.sp, color = TextSecondary)
                        } else {
                            vaultEntries.forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(OledSurfaceElevated)
                                        .border(1.dp, OledBorder, RoundedCornerShape(10.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("{{SECRET:${entry.handleName}}}", fontFamily = JetBrainsMono, fontSize = 11.sp, color = AccentAmber)
                                        Text(
                                            "${entry.providerLabel} • ${entry.maskedPreview}",
                                            fontFamily = JetBrainsMono,
                                            fontSize = 10.sp,
                                            color = TextSecondary
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = { onCopyVaultHandle(entry.handleName) }) {
                                            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy secret handle", tint = AccentAmber)
                                        }
                                        IconButton(onClick = { onDeleteVaultSecret(entry.handleName) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Shred secret", tint = TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OledCard(borderColor = AccentCyan.copy(alpha = 0.35f)) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Cloud Router & Brain UDS", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CloudProvider.entries.forEach { provider ->
                                val selected = settings.selectedCloudProvider.equals(provider.displayName, ignoreCase = true)
                                SelectChip(provider.displayName, selected, AccentCyan) {
                                    onUpdateSettings { it.copy(selectedCloudProvider = provider.displayName) }
                                }
                            }
                        }
                        SettingToggleRow(
                            title = "OpenRouter Auto-Fallback",
                            description = "Routes missing provider keys through OPENROUTER_API_KEY automatically.",
                            checked = settings.openRouterFailoverEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(openRouterFailoverEnabled = v) } }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = socketDraft,
                                onValueChange = { socketDraft = it },
                                label = { Text("UDS Socket Name", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    onUpdateSettings { it.copy(udsSocketName = socketDraft.trim().ifBlank { "lilith_brain_uds" }) }
                                    onShowMessage("UDS socket updated")
                                }
                            ) {
                                Text("Save", fontSize = 11.sp, color = AccentEmerald)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onCheckVaultKeys,
                                enabled = !isCheckingKeys,
                                modifier = Modifier.weight(1f).testTag("settings_check_keys_button")
                            ) {
                                Text(if (isCheckingKeys) "Checking..." else "Check Keys (Parallel)", fontSize = 11.sp, color = AccentAmber)
                            }
                            OutlinedButton(
                                onClick = onProbeBrainUds,
                                modifier = Modifier.weight(1f).testTag("settings_probe_uds_button")
                            ) {
                                Text("Probe Brain UDS", fontSize = 11.sp, color = AccentEmerald)
                            }
                        }
                        if (udsStatus != null) {
                            Text(
                                text = "UDS ${udsStatus.linkState.label}: ${udsStatus.detail}",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = if (udsStatus.reachable) AccentEmerald else TextSecondary
                            )
                        }
                        providerStatuses.forEach { status ->
                            val color = when (status.stateLabel) {
                                "ACTIVE" -> AccentEmerald
                                "FALLBACK", "ERROR" -> AccentAmber
                                else -> TextSecondary
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${status.provider.displayName}: ${status.detail}",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 9.sp,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                MonoBadge(status.stateLabel, color)
                            }
                        }
                        SettingToggleRow(
                            title = "Auto-Launch Local Brain UDS",
                            description = "Marks liblilith_brain.so for automatic startup when bundled in future builds.",
                            checked = settings.autoLaunchBrain,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoLaunchBrain = v) } }
                        )
                    }
                }
            }

            // ================= SYSTEM, HARDWARE & BACKUPS =================
            if (show(SettingsTab.SYSTEM)) {
                OledCard(borderColor = AccentCyan.copy(alpha = 0.4f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Local Model Scanner (SAF)", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                Text(
                                    "${settings.linkedFolderLabel} • ${scannedModels.size} file(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = onRescanModels,
                                    enabled = !isScanningModels,
                                    modifier = Modifier.testTag("settings_rescan_models")
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = "Rescan model folder", tint = AccentCyan)
                                }
                                OutlinedButton(
                                    onClick = { folderPicker.launch(null) },
                                    enabled = !isScanningModels,
                                    modifier = Modifier.testTag("settings_link_models_button")
                                ) {
                                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = AccentSilver, modifier = Modifier.size(16.dp))
                                    Text(" Scan", fontSize = 11.sp, color = TextPrimary)
                                }
                            }
                        }

                        if (isScanningModels) {
                            Text("Scanning folders recursively for .gguf, .bin, .onnx, and .safetensors...", fontFamily = JetBrainsMono, fontSize = 10.sp, color = AccentCyan)
                        } else if (scannedModels.isEmpty()) {
                            Text("No local model files indexed yet. Tap Scan to pick your offline models folder.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        } else {
                            scannedModels.take(12).forEach { model ->
                                val isOrch = settings.selectedOrchestratorModel == model.name
                                val isCode = settings.selectedCodingModel == model.name
                                val isVoice = settings.selectedVoiceModel == model.name
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(OledSurfaceElevated)
                                        .border(1.dp, if (isOrch || isCode || isVoice) AccentCyan.copy(alpha = 0.55f) else OledBorder, RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(model.name, fontFamily = JetBrainsMono, fontSize = 11.sp, color = TextPrimary, modifier = Modifier.weight(1f))
                                        MonoBadge(model.sizeDisplay, AccentEmerald)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        MonoBadge(model.format, TextSecondary)
                                        MonoBadge(model.category, AccentCyan)
                                        Spacer(modifier = Modifier.weight(1f))
                                        SlotPill("Orch", isOrch) { onAssignModelSlot("Orchestrator", model.name) }
                                        SlotPill("Code", isCode) { onAssignModelSlot("Coding", model.name) }
                                        SlotPill("Voice", isVoice) { onAssignModelSlot("Voice", model.name) }
                                    }
                                }
                            }
                        }
                    }
                }

                OledCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Memory & Thermal Guards", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        SettingToggleRow(
                            title = "StageGuard Single-Slot Lock",
                            description = "Drops previous heavy workload before allocating a new slot to prevent Android LMK kills.",
                            checked = settings.stageGuardEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(stageGuardEnabled = v) } }
                        )
                        SettingToggleRow(
                            title = "Default 3B Orchestrator Slot",
                            description = "Keeps Dolphin-3B designated as the default routing profile when returning home.",
                            checked = settings.defaultOrchestratorSlot,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(defaultOrchestratorSlot = v) } }
                        )
                        SettingToggleRow(
                            title = "Speculative 0.5B Draft Slot",
                            description = "Reserves optional metadata for fast draft decoding during coding workflows.",
                            checked = settings.speculativeDraftSlot,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(speculativeDraftSlot = v) } }
                        )
                        SettingToggleRow(
                            title = "Big-Core Affinity Policy",
                            description = "Marks heavy local worker tasks to prefer performance cores when supported.",
                            checked = settings.bigCoreAffinityEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(bigCoreAffinityEnabled = v) } }
                        )
                        SettingToggleRow(
                            title = "Sandbox Air-Gap Lock",
                            description = "Blocks network and secret handle access while running inside the Quarantine console.",
                            checked = settings.sandboxAirGapEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(sandboxAirGapEnabled = v) } }
                        )
                        SettingToggleRow(
                            title = "Hydra Active Foreground Monitor",
                            description = "Displays a live notification with RAM and temperature plus a quick STOP button.",
                            checked = settings.telemetryServiceRunning,
                            onCheckedChange = onToggleTelemetryService
                        )
                        SettingToggleRow(
                            title = "Keep Awake (Wake Lock)",
                            description = "Holds partial CPU wake lock & keeps screen on during long tasks.",
                            checked = settings.keepAwakeEnabled,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(keepAwakeEnabled = v) } }
                        )
                        Column {
                            Text(
                                "Thermal Throttle Threshold: ${settings.thermalLimitCelsius.toInt()}°C",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Slider(
                                value = settings.thermalLimitCelsius,
                                onValueChange = { v -> onUpdateSettings { it.copy(thermalLimitCelsius = v) } },
                                valueRange = 36f..50f,
                                colors = SliderDefaults.colors(thumbColor = AccentCyan, activeTrackColor = AccentCyan)
                            )
                        }
                    }
                }

                OledCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Waterfall Failover Chain", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        waterfallNodes.forEach { node ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(OledSurface)
                                    .border(1.dp, OledBorder, RoundedCornerShape(8.dp))
                                    .clickable { onCycleWaterfallStatus(node) }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("#${node.priorityOrder} ${node.modelName}", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text("${node.provider} • ${node.tokensUsed} tok", fontFamily = JetBrainsMono, fontSize = 10.sp, color = TextSecondary)
                                }
                                MonoBadge(
                                    node.status,
                                    when (node.status) {
                                        "Active" -> AccentEmerald
                                        "Needs Setup" -> AccentAmber
                                        else -> TextSecondary
                                    }
                                )
                            }
                        }
                    }
                }

                OledCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(".brainpack Backup", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Text("Exports Brain memories, Scratchpad notes, and Gotchas as portable JSON. Raw vault secrets are never included.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { exportLauncher.launch("hydra.brainpack.json") },
                                colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = OledBlack),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(" Export", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(46.dp)
                            ) {
                                Icon(Icons.Rounded.Upload, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                Text(" Import", fontSize = 12.sp, color = TextPrimary)
                            }
                        }
                    }
                }

                OledCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bootstrap Diagnostics Wizard", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Re-run live permission, Keystore, Room DB, native .so, and model folder checks.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                        }
                        OutlinedButton(
                            onClick = onReplayWizard,
                            modifier = Modifier.testTag("settings_replay_wizard_button")
                        ) {
                            Icon(Icons.Rounded.RocketLaunch, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(15.dp))
                            Text(" Run", fontSize = 11.sp, color = AccentCyan)
                        }
                    }
                }

                OutlinedButton(
                    onClick = { showResetDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("settings_reset_defaults_button")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, tint = StatusDanger, modifier = Modifier.size(16.dp))
                    Text(" Reset Preferences to Defaults", fontSize = 12.sp, color = StatusDanger)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }

    if (showVaultDialog) {
        var handle by remember { mutableStateOf("OPENROUTER_API_KEY") }
        var provider by remember { mutableStateOf("OpenRouter") }
        var secret by remember { mutableStateOf("") }
        val presets = listOf(
            "OPENROUTER_API_KEY" to "OpenRouter",
            "OPENAI_API_KEY" to "OpenAI + TTS",
            "ELEVENLABS_API_KEY" to "ElevenLabs TTS",
            "GROQ_API_KEY" to "Groq",
            "ANTHROPIC_API_KEY" to "Anthropic",
            "DEEPSEEK_API_KEY" to "DeepSeek"
        )
        AlertDialog(
            onDismissRequest = { showVaultDialog = false },
            containerColor = OledSurfaceElevated,
            title = { Text("Seal Secret in Keystore", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { (presetAlias, presetLabel) ->
                            SelectChip(presetAlias.removeSuffix("_API_KEY"), handle == presetAlias, AccentAmber) {
                                handle = presetAlias
                                provider = presetLabel
                            }
                        }
                    }
                    OutlinedTextField(value = handle, onValueChange = { handle = it }, label = { Text("Handle alias") }, singleLine = true)
                    OutlinedTextField(value = provider, onValueChange = { provider = it }, label = { Text("Provider label") }, singleLine = true)
                    OutlinedTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        label = { Text("Secret value") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddVaultSecret(handle, provider, secret)
                        secret = ""
                        showVaultDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentAmber, contentColor = OledBlack)
                ) { Text("Seal") }
            },
            dismissButton = {
                TextButton(onClick = { showVaultDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = OledSurfaceElevated,
            title = { Text("Reset Preferences?", color = TextPrimary) },
            text = { Text("Resets voice, speed, avatar, and guard toggles to defaults. Your Vault keys, linked folders, chats, and Brain memories stay safe.", color = TextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onResetDefaults()
                        showResetDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger, contentColor = OledBlack)
                ) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ChipGroupRow(
    title: String,
    options: List<String>,
    selected: String,
    accent: androidx.compose.ui.graphics.Color,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                SelectChip(option, selected.equals(option, ignoreCase = true), accent) {
                    onSelect(option)
                }
            }
        }
    }
}

@Composable
private fun SelectChip(
    label: String,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) accent.copy(alpha = 0.2f) else OledSurfaceElevated)
            .border(1.dp, if (selected) accent else OledBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMono,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 10.sp,
            color = if (selected) accent else TextSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun SlotPill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) AccentCyan else OledSurface)
            .border(1.dp, if (active) AccentCyan else OledBorder, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = if (active) OledBlack else TextSecondary
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = OledBlack, checkedTrackColor = AccentCyan)
        )
    }
}
