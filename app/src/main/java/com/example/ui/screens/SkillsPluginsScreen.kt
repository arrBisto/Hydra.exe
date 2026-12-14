package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.net.Uri
import com.example.core.ReaDossier
import com.example.core.SkillPlaybooks
import com.example.data.db.SkillEntity
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCobalt
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SkillsPluginsScreen(
    skills: List<SkillEntity>,
    reaDossier: ReaDossier? = null,
    isInspectingRea: Boolean = false,
    onHomeClick: () -> Unit,
    onToggleSkill: (SkillEntity) -> Unit,
    onInspectFileWithRea: (Uri) -> Unit = {},
    onDismissReaDossier: () -> Unit = {},
    onAnalyzeDossierInChat: (ReaDossier) -> Unit = {},
    onSaveDossierToBrain: (ReaDossier) -> Unit = {}
) {
    BackHandler(onBack = onHomeClick)

    val categories = listOf(
        "All",
        SkillPlaybooks.CATEGORY_BLENDER,
        SkillPlaybooks.CATEGORY_REA,
        SkillPlaybooks.CATEGORY_CRAFT,
        "Analysis",
        "Game Dev",
        "Crypto & Signing",
        "System & Web"
    )
    var selectedCategory by remember { mutableStateOf("All") }
    var expandedSkillId by remember { mutableStateOf<Long?>(null) }

    val reaFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onInspectFileWithRea(uri)
        }
    }

    val filtered = if (selectedCategory == "All") {
        skills
    } else {
        skills.filter { it.category == selectedCategory }
    }

    val activePlaybookCount = remember(skills) {
        skills.count { it.isEnabled && SkillPlaybooks.findByName(it.name) != null }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        WorkspaceTopBar(
            title = "Skills & Plugins",
            subtitle = "${skills.count { it.isEnabled }}/${skills.size} active • $activePlaybookCount AI playbooks armed",
            accent = AccentCobalt,
            onHomeClick = onHomeClick
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEach { cat ->
                val active = selectedCategory == cat
                val chipAccent = when (cat) {
                    SkillPlaybooks.CATEGORY_BLENDER -> AccentAmber
                    SkillPlaybooks.CATEGORY_REA -> AccentEmerald
                    SkillPlaybooks.CATEGORY_CRAFT -> AccentViolet
                    else -> AccentCobalt
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) chipAccent.copy(alpha = 0.2f) else OledSurface)
                        .border(1.dp, if (active) chipAccent else OledBorder, RoundedCornerShape(10.dp))
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                        .testTag("skill_category_${cat.lowercase().replace(" ", "_")}")
                ) {
                    Text(
                        text = cat,
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = if (active) chipAccent else TextSecondary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "rea_triage_card") {
                OledCard(borderColor = AccentEmerald.copy(alpha = 0.45f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = AccentEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "REA Static File Triage",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Text(
                                text = "Read-only SHA-256, ELF/APK/DEX/GLB/PE headers, entropy & strings dossier. Never executes files.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "Also available in Terminal as: rea <file>",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = TextSecondary.copy(alpha = 0.78f)
                            )
                        }
                        Button(
                            onClick = { reaFilePicker.launch(arrayOf("*/*")) },
                            enabled = !isInspectingRea,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentEmerald,
                                contentColor = OledBlack
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("rea_pick_file_button")
                        ) {
                            if (isInspectingRea) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = OledBlack
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.FileOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Inspect", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            items(filtered, key = { it.id }) { skill ->
                val playbook = remember(skill.name) { SkillPlaybooks.findByName(skill.name) }
                val isExpanded = expandedSkillId == skill.id
                val catColor = when (skill.category) {
                    SkillPlaybooks.CATEGORY_BLENDER -> AccentAmber
                    SkillPlaybooks.CATEGORY_REA -> AccentEmerald
                    SkillPlaybooks.CATEGORY_CRAFT -> AccentViolet
                    else -> AccentCobalt
                }
                val runtimeColor = when {
                    skill.runtime.contains("Lua") -> AccentViolet
                    skill.runtime.contains("CLI") -> AccentAmber
                    else -> AccentEmerald
                }
                OledCard(
                    borderColor = if (skill.isEnabled) catColor.copy(alpha = 0.5f) else OledBorder
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = playbook != null) {
                                expandedSkillId = if (isExpanded) null else skill.id
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = skill.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (playbook != null) {
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                            contentDescription = if (isExpanded) "Collapse playbook" else "Expand playbook",
                                            tint = TextSecondary.copy(alpha = 0.78f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = skill.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MonoBadge(skill.runtime, runtimeColor)
                                    MonoBadge(skill.ramFootprint, TextSecondary)
                                    MonoBadge(skill.category, catColor)
                                }
                            }
                            Switch(
                                checked = skill.isEnabled,
                                onCheckedChange = { onToggleSkill(skill) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = OledBlack,
                                    checkedTrackColor = catColor
                                ),
                                modifier = Modifier.testTag("skill_switch_${skill.id}")
                            )
                        }

                        AnimatedVisibility(visible = isExpanded && playbook != null) {
                            if (playbook != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(OledBlack)
                                        .border(1.dp, catColor.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "SOURCE: ${playbook.sourceRepo} • ${if (skill.isEnabled) "INJECTED INTO GEMINI CHAT" else "TOGGLE ON TO INJECT"}",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 9.sp,
                                        color = catColor
                                    )
                                    Text(
                                        text = playbook.promptGuidance,
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        color = TextSecondary,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (reaDossier != null) {
        AlertDialog(
            onDismissRequest = onDismissReaDossier,
            containerColor = OledSurfaceElevated,
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "REA Evidence Dossier",
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${reaDossier.fileName} • ${reaDossier.detectedFormat}",
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = AccentEmerald
                    )
                }
            },
            text = {
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                            .clip(RoundedCornerShape(10.dp))
                            .background(OledBlack)
                            .border(1.dp, OledBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = reaDossier.formatDossier(),
                            fontFamily = JetBrainsMono,
                            fontSize = 11.sp,
                            color = TextPrimary,
                            lineHeight = 16.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { onAnalyzeDossierInChat(reaDossier) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentCyan,
                        contentColor = OledBlack
                    ),
                    modifier = Modifier.testTag("rea_analyze_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Analyze in Chat", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(
                        onClick = { onSaveDossierToBrain(reaDossier) },
                        modifier = Modifier.testTag("rea_save_brain_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = AccentEmerald
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Save", fontSize = 12.sp, color = TextPrimary)
                    }
                    TextButton(
                        onClick = onDismissReaDossier,
                        modifier = Modifier.testTag("rea_close_dossier_button")
                    ) {
                        Text("Close", color = TextSecondary)
                    }
                }
            }
        )
    }
}
