package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.CustomBotEntity
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CustomBotsScreen(
    bots: List<CustomBotEntity>,
    onHomeClick: () -> Unit,
    onToggleBot: (CustomBotEntity) -> Unit,
    onCreateBot: (String, String, String, String, String) -> Unit,
    onDeleteBot: (Long) -> Unit
) {
    BackHandler(onBack = onHomeClick)
    var showAdd by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize().background(OledBlack)) {
        Column(modifier = Modifier.fillMaxSize()) {
            val activeCount = bots.count { it.isEnabled }
            WorkspaceTopBar(
                title = "Custom Bots",
                subtitle = "$activeCount active • OFF bots reserve 0 MB RAM",
                accent = AccentViolet,
                onHomeClick = onHomeClick
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(bots, key = { it.id }) { bot ->
                    val botColor = Color(bot.accentHex)
                    OledCard(
                        modifier = Modifier.fillMaxWidth(),
                        borderColor = if (bot.isEnabled) botColor.copy(alpha = 0.6f) else Color(0xFF1E1E24)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(bot.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                        MonoBadge(bot.handle, botColor)
                                    }
                                    Text(bot.role, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                }
                                Switch(
                                    checked = bot.isEnabled,
                                    onCheckedChange = { onToggleBot(bot) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = OledBlack,
                                        checkedTrackColor = botColor
                                    ),
                                    modifier = Modifier.testTag("bot_switch_${bot.id}")
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MonoBadge(
                                        if (bot.isEnabled) "${bot.ramBudgetMb} MB SLOT" else "0 MB RAM",
                                        if (bot.isEnabled) botColor else TextSecondary
                                    )
                                    MonoBadge(bot.voiceProfile, TextSecondary)
                                }
                                if (bot.handle != "@chief") {
                                    IconButton(onClick = { onDeleteBot(bot.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete bot", tint = TextSecondary)
                                    }
                                }
                            }

                            Text(
                                text = "${bot.assignedModel} • ${bot.skillsSummary}",
                                fontFamily = JetBrainsMono,
                                fontSize = 10.sp,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAdd = true },
            containerColor = AccentViolet,
            contentColor = OledBlack,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp)
                .testTag("add_bot_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Create custom bot")
        }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var handle by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("") }
        var voice by remember { mutableStateOf("af_sarah") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            containerColor = OledSurfaceElevated,
            title = { Text("Create Specialist Bot", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Bot name") }, singleLine = true)
                    OutlinedTextField(value = handle, onValueChange = { handle = it }, label = { Text("@handle") }, singleLine = true)
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Specialization") }, singleLine = true)
                    OutlinedTextField(value = voice, onValueChange = { voice = it }, label = { Text("Voice profile") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onCreateBot(name, handle, role, "Offline Sample (3B Slot)", voice)
                            showAdd = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentViolet, contentColor = OledBlack)
                ) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showAdd = false }) { Text("Cancel") }
            }
        )
    }
}
