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
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.SnapshotEntity
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentTeal
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SnapshotsScreen(
    snapshots: List<SnapshotEntity>,
    onHomeClick: () -> Unit,
    onCreateSnapshot: (String) -> Unit,
    onRestoreSnapshot: (SnapshotEntity) -> Unit
) {
    BackHandler(onBack = onHomeClick)
    var showCreate by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US) }

    Box(modifier = Modifier.fillMaxSize().background(OledBlack)) {
        Column(modifier = Modifier.fillMaxSize()) {
            WorkspaceTopBar(
                title = "Snapshots",
                subtitle = "${snapshots.size} restore points • 10s boot_clean watchdog active",
                accent = AccentTeal,
                onHomeClick = onHomeClick
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(snapshots, key = { it.id }) { snap ->
                    OledCard(borderColor = if (snap.bootClean) AccentTeal.copy(alpha = 0.45f) else StatusWarning.copy(alpha = 0.6f)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(snap.label, style = MaterialTheme.typography.titleSmall, color = TextPrimary, modifier = Modifier.weight(1f))
                                MonoBadge(
                                    if (snap.bootClean) "BOOT CLEAN" else "WATCHDOG",
                                    if (snap.bootClean) AccentEmerald else StatusWarning
                                )
                            }
                            Text(snap.reason, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${fmt.format(Date(snap.createdAt))} • ${snap.filesCount} files • ${snap.gotchasCount} gotchas",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 10.sp,
                                    color = TextSecondary
                                )
                                OutlinedButton(onClick = { onRestoreSnapshot(snap) }) {
                                    Icon(Icons.Rounded.Restore, contentDescription = null, tint = AccentTeal)
                                    Text(" Rollback", color = AccentTeal, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreate = true },
            containerColor = AccentTeal,
            contentColor = OledBlack,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp)
                .testTag("create_snapshot_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Create snapshot")
        }
    }

    if (showCreate) {
        var label by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = OledSurfaceElevated,
            title = { Text("Capture Restore Point", color = TextPrimary) },
            text = {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Snapshot label") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateSnapshot(label)
                        showCreate = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentTeal, contentColor = OledBlack)
                ) { Text("Capture") }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Cancel") }
            }
        )
    }
}
