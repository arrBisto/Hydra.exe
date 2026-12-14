package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.SkillEntity
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentCobalt
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun SkillsPluginsScreen(
    skills: List<SkillEntity>,
    onHomeClick: () -> Unit,
    onToggleSkill: (SkillEntity) -> Unit
) {
    BackHandler(onBack = onHomeClick)

    val categories = listOf("All", "Analysis", "Game Dev", "Crypto & Signing", "System & Web")
    var selectedCategory by remember { mutableStateOf("All") }
    val filtered = if (selectedCategory == "All") skills else skills.filter { it.category == selectedCategory }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        WorkspaceTopBar(
            title = "Skills & Plugins",
            subtitle = "${skills.count { it.isEnabled }}/${skills.size} active • Tier-1 LuaJIT & Sandbox",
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
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) AccentCobalt.copy(alpha = 0.2f) else OledSurface)
                        .border(1.dp, if (active) AccentCobalt else OledBorder, RoundedCornerShape(10.dp))
                        .clickable { selectedCategory = cat }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = cat,
                        fontFamily = JetBrainsMono,
                        fontSize = 11.sp,
                        color = if (active) AccentCobalt else TextSecondary
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(filtered, key = { it.id }) { skill ->
                val runtimeColor = if (skill.runtime.contains("Lua")) AccentViolet else AccentEmerald
                OledCard(
                    borderColor = if (skill.isEnabled) AccentCobalt.copy(alpha = 0.45f) else OledBorder
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(skill.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(skill.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MonoBadge(skill.runtime, runtimeColor)
                                MonoBadge(skill.ramFootprint, TextSecondary)
                                MonoBadge(skill.category, AccentCobalt)
                            }
                        }
                        Switch(
                            checked = skill.isEnabled,
                            onCheckedChange = { onToggleSkill(skill) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = OledBlack,
                                checkedTrackColor = AccentCobalt
                            ),
                            modifier = Modifier.testTag("skill_switch_${skill.id}")
                        )
                    }
                }
            }
        }
    }
}
