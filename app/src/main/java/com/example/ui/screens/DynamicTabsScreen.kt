package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import com.example.core.DynamicTabParser
import com.example.core.DynamicTabSchema
import com.example.core.DynamicWidget
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun DynamicTabsScreen(
    activeSchema: DynamicTabSchema,
    errorMessage: String?,
    onHomeClick: () -> Unit,
    onApplyJson: (String) -> Unit,
    onExecuteAction: (String) -> Unit
) {
    BackHandler(onBack = onHomeClick)

    var showEditor by remember { mutableStateOf(false) }
    var rawJsonDraft by remember(activeSchema.rawJson) { mutableStateOf(activeSchema.rawJson) }
    val accent = remember(activeSchema.accentHex) { Color(activeSchema.accentHex) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        WorkspaceTopBar(
            title = activeSchema.title,
            subtitle = activeSchema.subtitle,
            accent = accent,
            onHomeClick = onHomeClick,
            trailing = {
                IconButton(
                    onClick = { showEditor = !showEditor },
                    modifier = Modifier.testTag("dynamic_tabs_toggle_editor")
                ) {
                    Icon(
                        Icons.Rounded.Code,
                        contentDescription = "Edit JSON schema",
                        tint = if (showEditor) accent else TextSecondary
                    )
                }
            }
        )

        // Preset selector row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PresetPill("System Health", activeSchema.id == "system_health", accent) {
                onApplyJson(DynamicTabParser.presetSystemHealthJson)
            }
            PresetPill("Agent Control", activeSchema.id == "agent_control", accent) {
                onApplyJson(DynamicTabParser.presetAgentControlJson)
            }
            PresetPill(if (showEditor) "Hide JSON" else "Edit JSON", showEditor, AccentCyan) {
                showEditor = !showEditor
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedVisibility(visible = showEditor) {
                OledCard(borderColor = AccentCyan.copy(alpha = 0.55f)) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "JSON UI SCHEMA (DYNAMIC_TAB_SCHEMA)",
                            fontFamily = JetBrainsMono,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentCyan
                        )
                        OutlinedTextField(
                            value = rawJsonDraft,
                            onValueChange = { rawJsonDraft = it },
                            minLines = 6,
                            maxLines = 12,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AccentCyan,
                                unfocusedBorderColor = OledBorder,
                                focusedContainerColor = OledBlack,
                                unfocusedContainerColor = OledBlack,
                                focusedTextColor = TextPrimary,
                                unfocusedTextColor = TextPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dynamic_tabs_json_input")
                        )
                        if (!errorMessage.isNullOrBlank()) {
                            Text(errorMessage, fontFamily = JetBrainsMono, fontSize = 10.sp, color = StatusDanger)
                        }
                        Button(
                            onClick = {
                                onApplyJson(rawJsonDraft)
                                showEditor = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan, contentColor = OledBlack),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Render JSON Panel", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            activeSchema.widgets.forEach { widget ->
                when (widget) {
                    is DynamicWidget.MetricsGrid -> {
                        val rows = widget.items.chunked(2)
                        rows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                pair.forEach { item ->
                                    OledCard(
                                        modifier = Modifier.weight(1f),
                                        borderColor = accent.copy(alpha = 0.4f)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(item.label, fontFamily = JetBrainsMono, fontSize = 9.sp, color = TextSecondary)
                                            Text(item.value, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = accent)
                                            if (item.hint.isNotBlank()) {
                                                Text(item.hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                            }
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    is DynamicWidget.ProgressBarItem -> {
                        OledCard(borderColor = accent.copy(alpha = 0.35f)) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(widget.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    Text(widget.detail, fontFamily = JetBrainsMono, fontSize = 10.sp, color = accent)
                                }
                                LinearProgressIndicator(
                                    progress = { widget.value },
                                    color = accent,
                                    trackColor = OledSurfaceElevated,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }

                    is DynamicWidget.InfoCard -> {
                        OledCard(borderColor = accent.copy(alpha = 0.35f)) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(widget.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                    if (widget.badge.isNotBlank()) {
                                        MonoBadge(widget.badge, accent)
                                    }
                                }
                                Text(widget.body, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                    }

                    is DynamicWidget.ListBlock -> {
                        OledCard(borderColor = accent.copy(alpha = 0.35f)) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(widget.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                widget.rows.forEach { row ->
                                    Text("• $row", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                            }
                        }
                    }

                    is DynamicWidget.ActionButton -> {
                        Button(
                            onClick = { onExecuteAction(widget.command) },
                            colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.22f), contentColor = accent),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        ) {
                            Text(widget.label, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PresetPill(label: String, active: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) accent.copy(alpha = 0.2f) else OledSurface)
            .border(1.dp, if (active) accent else OledBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMono,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            color = if (active) accent else TextSecondary
        )
    }
}
