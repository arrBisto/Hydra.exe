package com.example.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SplashWizardScreen(
    currentStep: Int,
    logs: List<String>,
    isRunning: Boolean,
    scannedModelCount: Int,
    bundledLibsCount: Int,
    isScanningModels: Boolean,
    onScanModelFolder: (Uri) -> Unit,
    onRunBootstrap: () -> Unit,
    onSkipToLauncher: () -> Unit
) {
    var showLogs by remember { mutableStateOf(true) }
    val progress by animateFloatAsState(
        targetValue = (currentStep / 5f).coerceIn(0f, 1f),
        label = "wizard_progress"
    )

    val modelFolderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) onScanModelFolder(uri)
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRunBootstrap()
    }

    val steps = listOf(
        "Permissions" to "Mic & notifications (zero broad storage permissions)",
        "Brain & Vault" to "Room SQLite core + Android Keystore AES-256-GCM",
        "Sandbox & Native Check" to "$bundledLibsCount/5 native .so libs bundled (SELinux blocks runtime .so downloads)",
        "Skills & RAG Index" to "LuaJIT metadata, AST jump & Gotcha registry",
        "Model & Voice Scan" to "$scannedModelCount local .gguf/.bin/.onnx model file(s) indexed"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        // Hero Backdrop
        Image(
            painter = painterResource(R.drawable.img_hydra_hero),
            contentDescription = "Hydra neural processor backdrop",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.TopCenter)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            OledBlack.copy(alpha = 0.25f),
                            OledBlack.copy(alpha = 0.78f),
                            OledBlack
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(68.dp))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MonoBadge("FIRST-RUN BOOTSTRAP", AccentCyan)
                MonoBadge("OLED BLACK", AccentEmerald)
            }

            Text(
                text = "HYDRA.EXE",
                style = MaterialTheme.typography.displaySmall,
                color = TextPrimary,
                letterSpacing = 1.5.sp
            )
            Text(
                text = "Initialize local memory, hardware-backed vault encryption, isolated shell workspace, and live telemetry.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            OledCard(borderColor = OledBorder) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Bootstrap Progress",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "${(progress * 100).toInt()}%",
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = AccentCyan
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = AccentCyan,
                        trackColor = OledSurfaceElevated
                    )

                    steps.forEachIndexed { index, (title, detail) ->
                        val done = currentStep > index
                        val active = currentStep == index && isRunning
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = title,
                                tint = when {
                                    done -> AccentEmerald
                                    active -> AccentCyan
                                    else -> TextSecondary.copy(alpha = 0.5f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (done || active) TextPrimary else TextSecondary
                                )
                                Text(
                                    text = detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }
            }

            // Collapsible Live Log Drawer
            OledCard(borderColor = OledBorder, backgroundColor = OledSurface) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLogs = !showLogs }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isRunning) AccentCyan else AccentEmerald)
                            )
                            Text(
                                text = "LIVE BOOTSTRAP LOG",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = TextPrimary
                            )
                        }
                        Icon(
                            imageVector = if (showLogs) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle log drawer",
                            tint = TextSecondary
                        )
                    }
                    AnimatedVisibility(visible = showLogs) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF050508))
                                .border(1.dp, OledBorder)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (logs.isEmpty()) {
                                Text(
                                    text = "> Ready. Tap 'Grant & Initialize' to provision Hydra.exe.",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = TextSecondary
                                )
                            } else {
                                logs.forEach { line ->
                                    Text(
                                        text = line,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        color = if (line.contains("OK")) AccentEmerald else TextPrimary.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OledSurfaceElevated)
                    .border(1.dp, OledBorder, RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = "Privacy note",
                    tint = AccentEmerald,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Uses Android Photo Picker & SAF instead of broad storage access. All secrets stay encrypted in Android Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            OutlinedButton(
                onClick = { modelFolderPicker.launch(null) },
                enabled = !isRunning && !isScanningModels,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("wizard_scan_models_button")
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isScanningModels -> "Scanning Model Folder..."
                        scannedModelCount > 0 -> "Rescan Model Folder ($scannedModelCount found)"
                        else -> "Pick & Scan Model Folder (.gguf / .bin)"
                    },
                    color = AccentCyan
                )
            }

            Button(
                onClick = {
                    val perms = buildList {
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.toTypedArray()
                    permissionsLauncher.launch(perms)
                },
                enabled = !isRunning,
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentCyan,
                    contentColor = OledBlack
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("wizard_initialize_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.RocketLaunch,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isRunning) "Initializing Workstation..." else "Grant & Initialize",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = onSkipToLauncher,
                enabled = !isRunning,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("wizard_skip_button")
            ) {
                Text(
                    text = "Enter Command Launcher",
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
