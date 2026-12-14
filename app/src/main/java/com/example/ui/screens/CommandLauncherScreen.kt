package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.DeviceTelemetry
import com.example.ui.HydraWorkspace
import com.example.ui.components.MonoBadge
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentMagenta
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CommandLauncherScreen(
    telemetry: DeviceTelemetry,
    activeModelLabel: String,
    activeBotsCount: Int,
    swarmOnlineCount: Int,
    openTalkEnabled: Boolean,
    onOpenWorkspace: (HydraWorkspace) -> Unit,
    onQuickPromptSubmit: (String) -> Unit,
    onToggleOpenTalk: () -> Unit,
    onSleepRepair: () -> Unit
) {
    var quickPrompt by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        // Sticky Top Telemetry Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledBlack)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (telemetry.isThermalThrottled) StatusWarning else AccentEmerald)
                    )
                    Text(
                        text = "HYDRA.EXE",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        letterSpacing = 1.sp
                    )
                    MonoBadge(
                        text = "$activeBotsCount BOT ON",
                        accent = AccentCyan
                    )
                }

                // Quick Sleep Repair Pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(AccentMagenta.copy(alpha = 0.14f))
                        .border(1.dp, AccentMagenta.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                        .clickable(onClick = onSleepRepair)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("sleep_repair_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NightsStay,
                        contentDescription = "Sleep Repair",
                        tint = AccentMagenta,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Sleep Repair",
                        fontFamily = JetBrainsMono,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = AccentMagenta
                    )
                }
            }

            // Hardware telemetry pill strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(OledSurface)
                    .border(1.dp, OledBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryMetric("RAM", telemetry.ramDisplay, AccentCyan)
                TelemetryMetric(
                    "TEMP",
                    telemetry.tempDisplay,
                    if (telemetry.isThermalThrottled) StatusWarning else AccentEmerald
                )
                TelemetryMetric("SWARM", "$swarmOnlineCount ACTIVE", AccentMagenta)
                TelemetryMetric("MODEL", activeModelLabel, TextSecondary)
            }
        }

        // Scrollable Hero + 2x5 Workspace Tile Grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(span = { GridItemSpan(2) }) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, OledBorder, RoundedCornerShape(16.dp))
                ) {
                    Image(
                        painter = painterResource(R.drawable.img_hydra_hero),
                        contentDescription = "Hydra neural core hero art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        OledBlack.copy(alpha = 0.92f),
                                        OledBlack.copy(alpha = 0.55f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "COMMAND LAUNCHER",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = AccentCyan,
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "12 Full-Screen Workspaces",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                        Text(
                            text = telemetry.deviceLabel,
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            items(HydraWorkspace.entries) { workspace ->
                WorkspaceTile(
                    workspace = workspace,
                    onClick = { onOpenWorkspace(workspace) }
                )
            }

            item(span = { GridItemSpan(2) }) {
                Spacer(modifier = Modifier.height(6.dp))
            }
        }

        // Bottom Quick-Action Dock
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(OledBlack)
                .border(width = 1.dp, color = OledBorder)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = quickPrompt,
                    onValueChange = { quickPrompt = it },
                    placeholder = {
                        Text(
                            text = "Fast prompt, /status, or @chief...",
                            fontFamily = JetBrainsMono,
                            fontSize = 12.sp,
                            color = TextSecondary
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentCyan,
                        unfocusedBorderColor = OledBorder,
                        focusedContainerColor = OledSurface,
                        unfocusedContainerColor = OledSurface,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("quick_prompt_input")
                )

                // Send button
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (quickPrompt.isNotBlank()) AccentCyan else OledSurfaceElevated)
                        .border(1.dp, if (quickPrompt.isNotBlank()) AccentCyan else OledBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            if (quickPrompt.isNotBlank()) {
                                val toSend = quickPrompt
                                quickPrompt = ""
                                onQuickPromptSubmit(toSend)
                            }
                        }
                        .testTag("quick_prompt_send"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Send quick prompt",
                        tint = if (quickPrompt.isNotBlank()) OledBlack else TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Instant Open-Talk toggle
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (openTalkEnabled) AccentCyan else OledSurfaceElevated)
                        .border(1.dp, if (openTalkEnabled) AccentCyan else AccentCyan.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onToggleOpenTalk)
                        .testTag("open_talk_dock_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (openTalkEnabled) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                        contentDescription = "Toggle Open-Talk Voice",
                        tint = if (openTalkEnabled) OledBlack else AccentCyan,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryMetric(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            fontFamily = JetBrainsMono,
            fontSize = 8.sp,
            color = TextSecondary
        )
        Text(
            text = value,
            fontFamily = JetBrainsMono,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun WorkspaceTile(
    workspace: HydraWorkspace,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            .testTag(workspace.testTag),
        color = Color(0xFF0B0E15),
        shape = shape,
        border = BorderStroke(
            width = 1.25.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    workspace.accent.copy(alpha = 0.88f),
                    workspace.accent.copy(alpha = 0.48f),
                    workspace.accent.copy(alpha = 0.28f)
                )
            )
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            workspace.accent.copy(alpha = 0.30f),
                            workspace.accent.copy(alpha = 0.14f),
                            Color(0xFF0C0F16)
                        ),
                        start = Offset.Zero,
                        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                    )
                )
        ) {
            // Subtle top-edge frosted glass specular sheen
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.05f),
                                Color.White.copy(alpha = 0.32f),
                                workspace.accent.copy(alpha = 0.45f),
                                Color.White.copy(alpha = 0.05f)
                            )
                        )
                    )
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(workspace.accent.copy(alpha = 0.28f))
                        .border(1.dp, workspace.accent.copy(alpha = 0.82f), RoundedCornerShape(11.dp))
                        .align(Alignment.TopStart),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = workspace.icon,
                        contentDescription = workspace.title,
                        tint = workspace.accent,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = workspace.title,
                        style = MaterialTheme.typography.titleSmall.merge(
                            TextStyle(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                letterSpacing = 0.2.sp,
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.75f),
                                    offset = Offset(0f, 1.5f),
                                    blurRadius = 3f
                                )
                            )
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = workspace.subtitle,
                        style = TextStyle(
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Medium,
                            fontSize = 10.sp,
                            color = Color(0xFFE6ECF5),
                            letterSpacing = 0.1.sp,
                            shadow = Shadow(
                                color = Color.Black.copy(alpha = 0.7f),
                                offset = Offset(0f, 1f),
                                blurRadius = 2f
                            )
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
