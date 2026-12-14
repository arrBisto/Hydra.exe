package com.example.ui.screens

import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.KaliProfile
import com.example.core.KaliRootfsManager
import com.example.core.KaliWizardPhase
import com.example.core.KaliWizardState
import com.example.core.NativeLibStatus
import com.example.ui.KaliArchiveStatus
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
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
fun KaliRootfsTabContent(
    modifier: Modifier = Modifier,
    wizardState: KaliWizardState,
    kaliArchive: KaliArchiveStatus?,
    nativeLibChecks: List<NativeLibStatus>,
    nativeLibDirPath: String,
    onSelectProfile: (KaliProfile) -> Unit,
    onStartDownload: (KaliProfile) -> Unit,
    onCancelWizard: () -> Unit,
    onRemoveRootfs: () -> Unit,
    onInspectArchive: (Uri) -> Unit,
    onExtractLocalArchive: (Uri) -> Unit,
    onRefreshNativeChecks: () -> Unit
) {
    var showLogs by remember { mutableStateOf(true) }
    var confirmDelete by remember { mutableStateOf(false) }

    val verifyPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onInspectArchive(uri)
    }

    val extractPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onExtractLocalArchive(uri)
    }

    val installed = wizardState.installed
    val prootBundled = nativeLibChecks.any { it.fileName == "libproot.so" && it.bundled } &&
        nativeLibChecks.any { it.fileName == "libtalloc.so" && it.bundled } &&
        nativeLibChecks.any { it.fileName == "libhydra_bridge.so" && it.bundled }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Primary Kali Download & Extraction Wizard Card
        OledCard(borderColor = if (installed != null) AccentEmerald.copy(alpha = 0.55f) else AccentCyan.copy(alpha = 0.55f)) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kali Linux Setup Wizard",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Downloads official NetHunter ARM64 rootfs, checks SHA-256, and extracts to private storage.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    MonoBadge(
                        text = if (installed != null) "INSTALLED" else "NOT INSTALLED",
                        accent = if (installed != null) AccentEmerald else AccentAmber
                    )
                }

                // Installed Summary or Free Space
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(OledSurfaceElevated)
                        .border(1.dp, OledBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (installed != null) "${installed.profileLabel} • ${installed.extractedEntries} files" else "No rootfs extracted yet",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (installed != null) AccentEmerald else TextPrimary
                        )
                        Text(
                            text = "Free storage: ${KaliRootfsManager.formatBytes(wizardState.freeStorageBytes)}",
                            fontFamily = JetBrainsMono,
                            fontSize = 9.sp,
                            color = TextSecondary
                        )
                    }
                    if (installed != null) {
                        Text(
                            text = installed.sha256Short,
                            fontFamily = JetBrainsMono,
                            fontSize = 9.sp,
                            color = AccentCyan
                        )
                    }
                }

                // 4-step indicator strip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    listOf(
                        Triple(KaliWizardPhase.CHECKING, "1. Check", 0),
                        Triple(KaliWizardPhase.DOWNLOADING, "2. Download", 1),
                        Triple(KaliWizardPhase.VERIFYING, "3. Verify", 2),
                        Triple(KaliWizardPhase.EXTRACTING, "4. Extract", 3)
                    ).forEach { (stepPhase, label, idx) ->
                        val activeOrdinal = when (wizardState.phase) {
                            KaliWizardPhase.CHECKING -> 0
                            KaliWizardPhase.DOWNLOADING -> 1
                            KaliWizardPhase.VERIFYING -> 2
                            KaliWizardPhase.EXTRACTING -> 3
                            KaliWizardPhase.READY -> 4
                            else -> -1
                        }
                        val done = activeOrdinal > idx || (wizardState.phase == KaliWizardPhase.IDLE && installed != null)
                        val active = activeOrdinal == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    when {
                                        done -> AccentEmerald.copy(alpha = 0.18f)
                                        active -> AccentCyan.copy(alpha = 0.2f)
                                        else -> OledSurface
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        done -> AccentEmerald.copy(alpha = 0.65f)
                                        active -> AccentCyan
                                        else -> OledBorder
                                    },
                                    RoundedCornerShape(6.dp)
                                )
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = JetBrainsMono,
                                fontSize = 9.sp,
                                fontWeight = if (active || done) FontWeight.Bold else FontWeight.Normal,
                                color = when {
                                    done -> AccentEmerald
                                    active -> AccentCyan
                                    else -> TextSecondary
                                }
                            )
                        }
                    }
                }

                // Profile selector (Minimal / Nano / Full)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    KaliProfile.entries.forEach { profile ->
                        val selected = wizardState.selectedProfile == profile
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) AccentCyan.copy(alpha = 0.16f) else OledSurface)
                                .border(1.dp, if (selected) AccentCyan else OledBorder, RoundedCornerShape(10.dp))
                                .clickable(enabled = !wizardState.isBusy) { onSelectProfile(profile) }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .testTag("kali_profile_${profile.id}"),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = profile.label,
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (selected) AccentCyan else TextPrimary
                            )
                            Text(
                                text = profile.approxSizeLabel,
                                fontFamily = JetBrainsMono,
                                fontSize = 9.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }

                Text(
                    text = wizardState.selectedProfile.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                // Live progress bar & status message
                if (wizardState.isBusy || wizardState.phase == KaliWizardPhase.READY) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        if (wizardState.isBusy && wizardState.progress < 0f) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = AccentCyan,
                                trackColor = OledSurfaceElevated
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { wizardState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (wizardState.phase == KaliWizardPhase.READY) AccentEmerald else AccentCyan,
                                trackColor = OledSurfaceElevated
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = wizardState.statusMessage,
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = if (wizardState.phase == KaliWizardPhase.READY) AccentEmerald else TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            if (wizardState.phase == KaliWizardPhase.DOWNLOADING && wizardState.progress >= 0f) {
                                Text(
                                    text = "${(wizardState.progress * 100).toInt()}%",
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = AccentCyan
                                )
                            }
                        }
                    }
                }

                // Error banner
                if (!wizardState.errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1A090C))
                            .border(1.dp, StatusDanger.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.ErrorOutline, contentDescription = "Error", tint = StatusDanger, modifier = Modifier.size(18.dp))
                        Text(
                            text = wizardState.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Action Buttons
                if (wizardState.isBusy) {
                    OutlinedButton(
                        onClick = onCancelWizard,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("kali_wizard_cancel_button")
                    ) {
                        Icon(Icons.Rounded.Cancel, contentDescription = null, tint = StatusDanger, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cancel Download / Extract", color = StatusDanger, fontSize = 12.sp)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onStartDownload(wizardState.selectedProfile) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = OledBlack),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("kali_wizard_download_button")
                        ) {
                            Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (installed != null) "Reinstall ${wizardState.selectedProfile.label}" else "Download & Install ${wizardState.selectedProfile.label}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (installed != null) {
                            OutlinedButton(
                                onClick = { confirmDelete = true },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("kali_wizard_delete_button")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete Kali rootfs", tint = StatusDanger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                if (installed != null && !prootBundled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF1A1508))
                            .border(1.dp, AccentAmber.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(9.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Rootfs extracted! To launch live Kali inside the terminal, compile libproot.so, libtalloc.so, and libhydra_bridge.so into the APK via your GitHub build.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary
                        )
                    }
                }

                // Collapsible Live Log Drawer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF050608))
                        .border(1.dp, OledBorder, RoundedCornerShape(8.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLogs = !showLogs }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (wizardState.isBusy) AccentCyan else AccentEmerald)
                            )
                            Text("WIZARD LOG", fontFamily = JetBrainsMono, fontSize = 10.sp, color = TextPrimary)
                        }
                        Icon(
                            imageVector = if (showLogs) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle wizard log",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    AnimatedVisibility(visible = showLogs) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (wizardState.logs.isEmpty()) {
                                Text(
                                    text = "> Ready. Choose Minimal, Nano, or Full and tap Download & Install.",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                            } else {
                                wizardState.logs.takeLast(14).forEach { line ->
                                    Text(
                                        text = line,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 10.sp,
                                        color = when {
                                            line.contains("[ERROR]") -> StatusDanger
                                            line.contains("[DONE]") || line.contains("PASS") -> AccentEmerald
                                            else -> TextPrimary.copy(alpha = 0.9f)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Offline Local Archive Picker (Verify or Extract)
        OledCard(borderColor = OledBorder) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Or Import Local Archive (.tar.xz / .tar.gz)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                Text(
                    text = "Already downloaded a Kali rootfs tarball on your phone? Verify its SHA-256 read-only or extract it straight into app-private storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { verifyPicker.launch(arrayOf("application/x-xz", "application/gzip", "application/x-tar", "application/octet-stream", "*/*")) },
                        enabled = !wizardState.isBusy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("kali_inspect_archive_button")
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Verify Only", fontSize = 11.sp, color = AccentCyan)
                    }
                    OutlinedButton(
                        onClick = { extractPicker.launch(arrayOf("application/x-xz", "application/gzip", "application/x-tar", "application/octet-stream", "*/*")) },
                        enabled = !wizardState.isBusy,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .testTag("kali_extract_local_button")
                    ) {
                        Icon(Icons.Rounded.FolderZip, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Extract Archive", fontSize = 11.sp, color = AccentEmerald)
                    }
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

        // Native Engine Probe (jniLibs)
        OledCard(borderColor = AccentCyan.copy(alpha = 0.35f)) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Native Engine Probe (jniLibs)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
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
                    text = "Android 10+ blocks executing .so files downloaded at runtime. Bundle these via GitHub Actions before signing your APK.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                KaliStatusRow("Target ABI", Build.SUPPORTED_ABIS.firstOrNull() ?: "arm64-v8a")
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
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = OledSurfaceElevated,
            title = { Text("Delete Extracted Kali Rootfs?", color = TextPrimary) },
            text = {
                Text(
                    "This removes all extracted Kali files from app-private storage to free up space. You can re-download anytime.",
                    color = TextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onRemoveRootfs()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusDanger, contentColor = TextPrimary)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun KaliStatusRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(value, fontFamily = JetBrainsMono, fontSize = 10.sp, color = TextPrimary)
    }
}
