package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.db.AssetItemEntity
import com.example.ui.components.MonoBadge
import com.example.ui.components.OledCard
import com.example.ui.components.WorkspaceTopBar
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledBorder
import com.example.ui.theme.OledSurface
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AssetLibraryScreen(
    assets: List<AssetItemEntity>,
    onHomeClick: () -> Unit,
    onPlayAudioPreview: () -> Unit,
    onAddPickedAsset: (String, String) -> Unit
) {
    BackHandler(onBack = onHomeClick)

    val categories = listOf("All", "Sprites", "3D_Models", "Shaders", "SFX", "Game_Logic")
    var selectedCat by remember { mutableStateOf("All") }
    val filtered = if (selectedCat == "All") assets else assets.filter { it.category == selectedCat }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast("/") ?: "picked_asset.png"
            onAddPickedAsset(name, "Photo Picker Image")
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(OledBlack)) {
        Column(modifier = Modifier.fillMaxSize()) {
            WorkspaceTopBar(
                title = "Asset Library",
                subtitle = "${assets.size} indexed items • RAG-ready catalog",
                accent = AccentCoral,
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
                    val active = selectedCat == cat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (active) AccentCoral.copy(alpha = 0.2f) else OledSurface)
                            .border(1.dp, if (active) AccentCoral else OledBorder, RoundedCornerShape(10.dp))
                            .clickable { selectedCat = cat }
                            .padding(horizontal = 11.dp, vertical = 6.dp)
                    ) {
                        Text(cat, fontFamily = JetBrainsMono, fontSize = 10.sp, color = if (active) AccentCoral else TextSecondary)
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 84.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { asset ->
                    OledCard(
                        borderColor = AccentCoral.copy(alpha = 0.35f),
                        modifier = Modifier.clickable {
                            if (asset.previewKey == "audio") onPlayAudioPreview()
                        }
                    ) {
                        Column {
                            AssetPreviewMedia(previewKey = asset.previewKey, name = asset.name)
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = asset.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = asset.format,
                                    fontFamily = JetBrainsMono,
                                    fontSize = 9.sp,
                                    color = TextSecondary,
                                    maxLines = 1
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    MonoBadge(asset.sizeLabel, AccentCoral)
                                    if (asset.previewKey == "audio") {
                                        MonoBadge("PLAY", AccentCyan)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            containerColor = AccentCoral,
            contentColor = OledBlack,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(16.dp)
                .testTag("asset_import_fab")
        ) {
            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = "Import media via Photo Picker")
        }
    }
}

@Composable
private fun AssetPreviewMedia(previewKey: String, name: String) {
    val drawableRes = when (previewKey) {
        "img_asset_sprite_mech" -> R.drawable.img_asset_sprite_mech
        "img_asset_mesh_core" -> R.drawable.img_asset_mesh_core
        "img_asset_shader_wave" -> R.drawable.img_asset_shader_wave
        "img_hydra_hero" -> R.drawable.img_hydra_hero
        else -> null
    }
    if (drawableRes != null) {
        Image(
            painter = painterResource(drawableRes),
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .background(OledBlack)
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .background(OledSurfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (previewKey == "audio") Icons.Rounded.PlayArrow else Icons.Rounded.Code,
                contentDescription = name,
                tint = if (previewKey == "audio") AccentCyan else AccentCoral,
                modifier = Modifier.size(36.dp)
            )
        }
    }
}
