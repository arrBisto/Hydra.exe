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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.BrainBm25Retriever
import com.example.data.db.BrainEntryEntity
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentMagenta
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun BrainMemoryScreen(
    entries: List<BrainEntryEntity>,
    isImportingToolRag: Boolean = false,
    onHomeClick: () -> Unit,
    onAddEntry: (String, String, String, String) -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onRunSleepConsolidation: () -> Unit,
    onImportToolRagJsonl: (Uri) -> Unit = {}
) {
    BackHandler(onBack = onHomeClick)

    val buckets = listOf("Hippocampus", "LongTerm", "Scratchpad", "Gotchas", "ToolRAG")
    var selectedBucket by remember { mutableStateOf("Hippocampus") }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }

    val jsonlPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedBucket = "ToolRAG"
            onImportToolRagJsonl(uri)
        }
    }

    val isSearching = searchQuery.isNotBlank()
    val rankedResults = remember(entries, searchQuery) {
        if (searchQuery.isBlank()) emptyList()
        else BrainBm25Retriever.search(entries, searchQuery, limit = 30)
    }
    val visibleEntries = remember(entries, selectedBucket) {
        entries.filter { it.bucket == selectedBucket }
    }

    Box(modifier = Modifier.fillMaxSize().background(OledBlack)) {
        Column(modifier = Modifier.fillMaxSize()) {
            WorkspaceTopBar(
                title = "Brain & Memory",
                subtitle = "${entries.size} records • BM25 auto-retrieval active",
                accent = AccentMagenta,
                onHomeClick = onHomeClick
            )

            // Sleep Repair + Offline ToolRAG JSONL Import Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRunSleepConsolidation,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentMagenta, contentColor = OledBlack),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("brain_sleep_repair_button")
                ) {
                    Icon(Icons.Rounded.NightsStay, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sleep Repair", style = MaterialTheme.typography.titleSmall)
                }

                OutlinedButton(
                    onClick = { jsonlPicker.launch(arrayOf("*/*")) },
                    enabled = !isImportingToolRag,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("brain_import_tool_rag_button")
                ) {
                    if (isImportingToolRag) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentEmerald)
                    } else {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("RAG .jsonl", fontFamily = JetBrainsMono, fontSize = 11.sp, color = AccentEmerald)
                }
            }

            // BM25 Search across all Brain & ToolRAG buckets
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text("BM25 search all memories & ToolRAG...", fontFamily = JetBrainsMono, fontSize = 11.sp, color = TextSecondary)
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = "Search", tint = AccentCyan, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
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
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .testTag("brain_bm25_search_input")
            )

            if (!isSearching) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    buckets.forEach { bucket ->
                        val count = entries.count { it.bucket == bucket }
                        val active = selectedBucket == bucket
                        val bucketAccent = if (bucket == "ToolRAG") AccentEmerald else AccentMagenta
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) bucketAccent.copy(alpha = 0.2f) else OledSurface)
                                .border(1.dp, if (active) bucketAccent else OledBorder, RoundedCornerShape(10.dp))
                                .clickable { selectedBucket = bucket }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                                .testTag("brain_bucket_${bucket.lowercase()}")
                        ) {
                            Text(
                                text = "$bucket ($count)",
                                fontFamily = JetBrainsMono,
                                fontSize = 11.sp,
                                color = if (active) bucketAccent else TextSecondary
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "${rankedResults.size} BM25 ranked hit(s) across all buckets",
                    fontFamily = JetBrainsMono,
                    fontSize = 10.sp,
                    color = AccentCyan,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isSearching) {
                    items(rankedResults, key = { it.entry.id }) { ranked ->
                        val item = ranked.entry
                        val cardAccent = if (item.bucket == "ToolRAG") AccentEmerald else AccentCyan
                        OledCard(borderColor = cardAccent.copy(alpha = 0.45f)) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, modifier = Modifier.weight(1f))
                                    MonoBadge("BM25 ${String.format(Locale.US, "%.2f", ranked.score)}", AccentCyan)
                                }
                                Text(item.content, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    MonoBadge(item.bucket, cardAccent)
                                    MonoBadge(item.tag, TextSecondary)
                                }
                            }
                        }
                    }
                } else {
                    if (visibleEntries.isEmpty()) {
                        item {
                            OledCard(borderColor = OledBorder) {
                                Text(
                                    text = if (selectedBucket == "ToolRAG") {
                                        "No offline Tool API RAG records yet. Tap 'RAG .jsonl' above to import godot_blender_rag.jsonl (or any JSONL docstrings). Top matches auto-inject into Gemini chat."
                                    } else {
                                        "No entries in $selectedBucket yet. Tap + to add one."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                    items(visibleEntries, key = { it.id }) { item ->
                        val cardAccent = if (item.bucket == "ToolRAG") AccentEmerald else AccentMagenta
                        OledCard(borderColor = cardAccent.copy(alpha = 0.35f)) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { onDeleteEntry(item.id) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(item.content, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                                MonoBadge(item.tag, cardAccent)
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = AccentMagenta,
            contentColor = OledBlack,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp)
                .testTag("add_memory_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Add memory record")
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        var tag by remember { mutableStateOf("note") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = OledSurfaceElevated,
            title = { Text("Add to $selectedBucket", color = TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Content / Rule") }, minLines = 2)
                    OutlinedTextField(value = tag, onValueChange = { tag = it }, label = { Text("Tag") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (title.isNotBlank() && content.isNotBlank()) {
                            onAddEntry(selectedBucket, title, content, tag)
                            showAddDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentMagenta, contentColor = OledBlack)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}
