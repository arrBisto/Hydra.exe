package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.horizontalScroll
import com.example.core.BrainUdsStatus
import com.example.core.CloudProvider
import com.example.core.HydraSettings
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
import com.example.ui.theme.AccentSilver
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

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
    onCheckVaultKeys: () -> Unit = {}
) {
    BackHandler(onBack = onHomeClick)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showVaultDialog by remember { mutableStateOf(false) }

    val totalTokens = waterfallNodes.sumOf { it.tokensUsed }
    val voices = listOf("af_bella", "af_sarah", "am_adam", "bf_emma")

    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            onScanModelFolder(uri)
        }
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
                if (!text.isNullOrBlank()) {
                    onImportBrainpack(text)
                }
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
            subtitle = "Hardware Guard • Black Box Vault • Brainpack",
            accent = AccentSilver,
            onHomeClick = onHomeClick
        )

        // Sticky Top Unified Token Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledSurfaceElevated)
                .border(1.dp, OledBorder)
                .padding(horizontal = 14.dp, vertical = 10.dp),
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
            MonoBadge(
                "${waterfallNodes.count { it.status == "Active" }} ACTIVE • ${waterfallNodes.size} NODES",
                AccentEmerald
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Real SAF Local Model Scanner (.gguf / .bin / .onnx / .safetensors)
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
                        Text(
                            "Scanning folders recursively for .gguf, .bin, .onnx, and .safetensors...",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = AccentCyan
                        )
                    } else if (scannedModels.isEmpty()) {
                        Text(
                            "No local model files indexed yet. Tap Scan and choose your offline models folder (e.g., Download/Ai offline models).",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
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
                                    .border(
                                        1.dp,
                                        if (isOrch || isCode || isVoice) AccentCyan.copy(alpha = 0.55f) else OledBorder,
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = model.name,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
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
                        if (scannedModels.size > 12) {
                            Text(
                                "+ ${scannedModels.size - 12} more indexed file(s)",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            // Hardware & Memory Guard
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
                        description = "Holds partial CPU wake lock & keeps screen on during long Kali downloads or Brain tasks.",
                        checked = settings.keepAwakeEnabled,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(keepAwakeEnabled = v) } }
                    )

                    Column {
                        Text(
                            "Thermal Throttle Threshold: ${settings.thermalLimitCelsius.toInt()}°C",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            "Shows a warning indicator in the telemetry bar when battery/chassis temp exceeds this mark.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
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

            // Voice Picker & Sensitivity
            OledCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Voice & Open-Talk", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "Maps pitch and cadence profiles for on-device sentence-chunked TextToSpeech playback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        voices.forEach { voice ->
                            val selected = settings.activeVoiceProfile == voice
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) AccentCyan.copy(alpha = 0.2f) else OledSurfaceElevated)
                                    .border(1.dp, if (selected) AccentCyan else OledBorder, RoundedCornerShape(8.dp))
                                    .clickable { onUpdateSettings { it.copy(activeVoiceProfile = voice) } }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(voice, fontFamily = JetBrainsMono, fontSize = 10.sp, color = if (selected) AccentCyan else TextSecondary)
                            }
                        }
                    }
                    Text(
                        "Open-Talk Sensitivity: ${(settings.openTalkSensitivity * 100).toInt()}%",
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

            // Black Box Vault (Android Keystore AES-256-GCM)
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
                        "Secrets are encrypted on device with Android Keystore AES-256-GCM. Only opaque handles ({{SECRET:*}}) appear in UI metadata.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    if (vaultEntries.isEmpty()) {
                        Text(
                            "No sealed handles stored yet.",
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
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
                                    Text(
                                        "{{SECRET:${entry.handleName}}}",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        color = AccentAmber
                                    )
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

            // Inference Provider & Brain UDS Controls
            OledCard(borderColor = AccentCyan.copy(alpha = 0.35f)) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Cloud Router & Brain UDS", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "Default Gemini uses keyless Firebase AI Logic. Other providers stream via HTTPS using keys sealed in your Vault above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CloudProvider.entries.forEach { provider ->
                            val selected = settings.selectedCloudProvider.equals(provider.displayName, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) AccentCyan.copy(alpha = 0.2f) else OledSurfaceElevated)
                                    .border(1.dp, if (selected) AccentCyan else OledBorder, RoundedCornerShape(8.dp))
                                    .clickable { onUpdateSettings { it.copy(selectedCloudProvider = provider.displayName) } }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    provider.displayName,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    color = if (selected) AccentCyan else TextSecondary
                                )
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCheckVaultKeys,
                            enabled = !isCheckingKeys,
                            modifier = Modifier.weight(1f).testTag("settings_check_keys_button")
                        ) {
                            Text(if (isCheckingKeys) "Checking..." else "Check Vault Keys", fontSize = 11.sp, color = AccentAmber)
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
                            "FALLBACK" -> AccentAmber
                            "ERROR" -> AccentAmber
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

            // Waterfall Failover Status
            OledCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Waterfall Failover Chain", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "Ordered routing list. Firebase AI Logic (Gemini) is active at priority #1 with automatic fallback from gemini-4-hydrogen to gemini-3.5-flash-lite.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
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
                                Text(
                                    "#${node.priorityOrder} ${node.modelName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    "${node.provider} • ${node.tokensUsed} tok",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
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

            // .brainpack Export / Import
            OledCard {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(".brainpack Backup", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        "Exports Brain memories, Scratchpad notes, and Gotchas as portable JSON. Raw vault secrets are never included.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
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

            // Re-run Bootstrap Diagnostics Wizard
            OledCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bootstrap Diagnostics Wizard", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                        Text(
                            "Re-run live permission, Keystore, Room DB, native .so, and model folder checks.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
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

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showVaultDialog) {
        var handle by remember { mutableStateOf("OPENROUTER_KEY") }
        var provider by remember { mutableStateOf("OpenRouter") }
        var secret by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showVaultDialog = false },
            containerColor = OledSurfaceElevated,
            title = { Text("Seal Secret in Keystore", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
