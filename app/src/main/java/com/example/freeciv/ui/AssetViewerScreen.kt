package com.example.freeciv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.LaurelGold
import com.example.ui.theme.TyrianCrimson
import com.example.voxel.FreecivMapGLView
import com.example.voxel.MatchStyle
import com.example.voxel.SceneRenderMode
import com.example.voxel.VoxelExtraId
import com.example.voxel.VoxelSceneSnapshot
import com.example.voxel.VoxelTileId
import com.example.voxel.VoxelUnitId

@Composable
fun AssetViewerScreen(
    uiState: FreecivUiState,
    sceneSnapshot: VoxelSceneSnapshot,
    onBack: () -> Unit,
    onUpdateViewer: ((AssetViewerUiState) -> AssetViewerUiState) -> Unit,
    onResetCamera: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onStatsUpdated: (Int, Int) -> Unit
) {
    val viewer = uiState.assetViewer
    val activeTile = VoxelTileId.entries.getOrElse(viewer.activeTileIndex) { VoxelTileId.FOREST }
    var panelTab by remember { mutableIntStateOf(0) } // 0=Tiles, 1=Blending, 2=Extras(23), 3=Units(51)

    Box(modifier = Modifier.fillMaxSize()) {
        FreecivMapGLView(
            snapshot = sceneSnapshot,
            cameraCommand = uiState.cameraCommand,
            onTileTapped = { _, _ -> },
            onStatsUpdated = onStatsUpdated,
            modifier = Modifier.fillMaxSize()
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(10.dp)
        ) {
            val isLandscape = maxWidth > maxHeight && maxWidth >= 560.dp

            // Top Banner
            MarbleTabletCard(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth(),
                goldBorder = true,
                contentPadding = PaddingValues(0.dp)
            ) {
                CrimsonImperialBanner(
                    title = "3D Asset Viewer",
                    subtitle = "${activeTile.num} ${activeTile.displayName}  •  ${viewer.meshCount} meshes / ${viewer.triCount} tris",
                    icon = Icons.Default.ViewInAr,
                    trailing = {
                        IconButton(onClick = onZoomOut, modifier = Modifier.testTag("codex_zoom_out_button")) {
                            Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", tint = LaurelGold)
                        }
                        IconButton(onClick = onZoomIn, modifier = Modifier.testTag("codex_zoom_in_button")) {
                            Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", tint = LaurelGold)
                        }
                        IconButton(onClick = onResetCamera, modifier = Modifier.testTag("codex_reset_camera_button")) {
                            Icon(Icons.Default.CenterFocusStrong, contentDescription = "Reset Camera", tint = LaurelGold)
                        }
                        IconButton(onClick = onBack, modifier = Modifier.testTag("codex_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color(0xFFFFF8EC))
                        }
                    }
                )
            }

            // Control Panel
            MarbleTabletCard(
                modifier = if (isLandscape) {
                    Modifier.align(Alignment.BottomEnd).padding(top = 64.dp).width(350.dp).fillMaxHeight()
                } else {
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 285.dp)
                },
                goldBorder = true,
                contentPadding = PaddingValues(10.dp)
            ) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    // Render Mode Selector
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            SceneRenderMode.CODEX_SINGLE to "Single Tile",
                            SceneRenderMode.CODEX_GRID_19 to "All 19 Tiles",
                            SceneRenderMode.CODEX_RANDOM_MAP to "6×6 Map"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = viewer.renderMode == mode && !viewer.soloUnitMode,
                                onClick = {
                                    onUpdateViewer { it.copy(renderMode = mode, soloUnitMode = false) }
                                },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TyrianCrimson,
                                    selectedLabelColor = Color(0xFFFFF8EC)
                                ),
                                modifier = Modifier.testTag("codex_mode_${mode.name}")
                            )
                        }
                        FilterChip(
                            selected = viewer.autoRotate,
                            onClick = { onUpdateViewer { it.copy(autoRotate = !it.autoRotate) } },
                            label = { Text("Spin") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("codex_spin_chip")
                        )
                        FilterChip(
                            selected = viewer.animateScene,
                            onClick = { onUpdateViewer { it.copy(animateScene = !it.animateScene) } },
                            label = { Text("Animate") },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("codex_anim_chip")
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    // Inspector Section Tabs
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("19 Terrains", "Blending", "23 Extras (${viewer.activeExtras.size})", "51 Units (${viewer.activeUnits.size})").forEachIndexed { idx, title ->
                            FilterChip(
                                selected = panelTab == idx,
                                onClick = { panelTab = idx },
                                label = { Text(title) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = BurnishedGold,
                                    selectedLabelColor = Color(0xFF1F1A17)
                                ),
                                modifier = Modifier.testTag("codex_tab_$idx")
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    when (panelTab) {
                        0 -> {
                            Text(activeTile.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VoxelTileId.entries.forEachIndexed { idx, tile ->
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = if (viewer.activeTileIndex == idx) TyrianCrimson else MaterialTheme.colorScheme.surfaceVariant,
                                        border = BorderStroke(1.dp, if (viewer.activeTileIndex == idx) LaurelGold else MaterialTheme.colorScheme.outline),
                                        modifier = Modifier
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable {
                                                onUpdateViewer {
                                                    it.copy(
                                                        activeTileIndex = idx,
                                                        renderMode = SceneRenderMode.CODEX_SINGLE,
                                                        soloUnitMode = false
                                                    )
                                                }
                                            }
                                            .testTag("codex_tile_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .background(Color(tile.badgeColorHex))
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "${tile.num} ${tile.displayName}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (viewer.activeTileIndex == idx) Color(0xFFFFF8EC) else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MatchStyle.entries.forEach { ms ->
                                    FilterChip(
                                        selected = viewer.matchStyle == ms,
                                        onClick = { onUpdateViewer { it.copy(matchStyle = ms) } },
                                        label = { Text("MATCH_${ms.name}") },
                                        modifier = Modifier.testTag("codex_match_${ms.name}")
                                    )
                                }
                                FilterChip(
                                    selected = viewer.blendNeighbors,
                                    onClick = { onUpdateViewer { it.copy(blendNeighbors = !it.blendNeighbors) } },
                                    label = { Text("Blend Edges") },
                                    modifier = Modifier.testTag("codex_blend_edges")
                                )
                            }
                            if (viewer.renderMode == SceneRenderMode.CODEX_RANDOM_MAP) {
                                MarbleOutlineButton(
                                    text = "Regenerate 6×6 Map",
                                    onClick = { onUpdateViewer { it.copy(randomMapSeed = it.randomMapSeed + 137) } },
                                    icon = Icons.Default.Refresh,
                                    modifier = Modifier.fillMaxWidth().testTag("codex_new_seed_button")
                                )
                            } else {
                                val presets = listOf(null, VoxelTileId.MEADOW, VoxelTileId.OCEAN, VoxelTileId.FOREST, VoxelTileId.DESERT)
                                val cycle: (VoxelTileId?) -> VoxelTileId? = { cur ->
                                    presets[(presets.indexOf(cur) + 1) % presets.size]
                                }
                                Text("Tap cardinal directions to cycle neighbor terrain:", style = MaterialTheme.typography.bodySmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = true, onClick = {
                                        onUpdateViewer { it.copy(singleNeighbors = it.singleNeighbors.copy(n = cycle(it.singleNeighbors.n))) }
                                    }, label = { Text("N: ${viewer.singleNeighbors.n?.displayName ?: "Same"}") })
                                    FilterChip(selected = true, onClick = {
                                        onUpdateViewer { it.copy(singleNeighbors = it.singleNeighbors.copy(s = cycle(it.singleNeighbors.s))) }
                                    }, label = { Text("S: ${viewer.singleNeighbors.s?.displayName ?: "Same"}") })
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    FilterChip(selected = true, onClick = {
                                        onUpdateViewer { it.copy(singleNeighbors = it.singleNeighbors.copy(w = cycle(it.singleNeighbors.w))) }
                                    }, label = { Text("W: ${viewer.singleNeighbors.w?.displayName ?: "Same"}") })
                                    FilterChip(selected = true, onClick = {
                                        onUpdateViewer { it.copy(singleNeighbors = it.singleNeighbors.copy(e = cycle(it.singleNeighbors.e))) }
                                    }, label = { Text("E: ${viewer.singleNeighbors.e?.displayName ?: "Same"}") })
                                }
                            }
                        }
                        2 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = viewer.activeExtras.isEmpty(),
                                    onClick = { onUpdateViewer { it.copy(activeExtras = emptySet()) } },
                                    label = { Text("Clear") },
                                    modifier = Modifier.testTag("codex_extras_clear")
                                )
                                VoxelExtraId.entries.forEach { extra ->
                                    val on = extra in viewer.activeExtras
                                    FilterChip(
                                        selected = on,
                                        onClick = {
                                            onUpdateViewer {
                                                val next = if (on) it.activeExtras - extra else it.activeExtras + extra
                                                it.copy(activeExtras = next, renderMode = SceneRenderMode.CODEX_SINGLE, soloUnitMode = false)
                                            }
                                        },
                                        label = { Text(extra.displayName) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TyrianCrimson,
                                            selectedLabelColor = Color(0xFFFFF8EC)
                                        ),
                                        modifier = Modifier.testTag("codex_extra_${extra.id}")
                                    )
                                }
                            }
                        }
                        3 -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = viewer.soloUnitMode,
                                    onClick = {
                                        onUpdateViewer {
                                            it.copy(
                                                soloUnitMode = !it.soloUnitMode,
                                                renderMode = SceneRenderMode.CODEX_SINGLE
                                            )
                                        }
                                    },
                                    label = { Text("Turntable Solo") },
                                    modifier = Modifier.testTag("codex_unit_solo_toggle")
                                )
                                FilterChip(
                                    selected = viewer.activeUnits.isEmpty(),
                                    onClick = { onUpdateViewer { it.copy(activeUnits = emptyList(), soloUnitMode = false) } },
                                    label = { Text("Clear Units") },
                                    modifier = Modifier.testTag("codex_units_clear")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                VoxelUnitId.entries.forEach { unit ->
                                    val on = unit in viewer.activeUnits
                                    FilterChip(
                                        selected = on,
                                        onClick = {
                                            onUpdateViewer {
                                                val next = if (on) it.activeUnits - unit else listOf(unit) + it.activeUnits.take(3)
                                                it.copy(activeUnits = next, renderMode = SceneRenderMode.CODEX_SINGLE)
                                            }
                                        },
                                        label = { Text(unit.displayName) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = TyrianCrimson,
                                            selectedLabelColor = Color(0xFFFFF8EC)
                                        ),
                                        modifier = Modifier.testTag("codex_unit_${unit.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
