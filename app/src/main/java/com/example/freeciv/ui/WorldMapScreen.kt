package com.example.freeciv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddRoad
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DirectionsBoat
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.freeciv.model.ClientCity
import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.ClientUnit
import com.example.freeciv.model.MapTileState
import com.example.freeciv.model.MapTopology
import com.example.freeciv.model.UnitOrderType
import com.example.freeciv.net.FreecivActionIds
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.LaurelGold
import com.example.ui.theme.TyrianCrimson
import com.example.ui.theme.YieldGoldColor
import com.example.ui.theme.classicalAccentColor
import com.example.voxel.FreecivMapGLView
import com.example.voxel.ProjectedCityBillboard
import com.example.voxel.TileVisibility
import com.example.voxel.UnitDomain
import com.example.voxel.VoxelSceneSnapshot
import com.example.voxel.VoxelUnitId
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun WorldMapScreen(
    uiState: FreecivUiState,
    sceneSnapshot: VoxelSceneSnapshot,
    onTileTapped: (Int, Int) -> Unit,
    onNextIdleUnit: () -> Unit,
    onCycleTileUnit: () -> Unit,
    onFocusCoord: (Int, Int) -> Unit,
    onResetCamera: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    unitActions: UnitActionCallbacks,
    onEndTurn: () -> Unit,
    onOpenCity: (Int) -> Unit,
    onOpenTech: () -> Unit,
    onOpenDiplomacy: () -> Unit,
    onOpenConsole: () -> Unit,
    onOpenRates: () -> Unit,
    onOpenMenu: () -> Unit,
    onRequestCityNameSuggestion: (Int) -> Unit = {}
) {
    var showFoundCityDialog by remember { mutableStateOf(false) }
    var showAllActionsDialog by remember { mutableStateOf(false) }
    var showAirliftDialog by remember { mutableStateOf(false) }
    var cityBillboards by remember { mutableStateOf<List<ProjectedCityBillboard>>(emptyList()) }

    val game = uiState.game
    val player = game.myPlayer
    val selectedUnit = uiState.selectedUnitId?.let { game.units[it] }
    val selectedCoord = uiState.selectedTile ?: selectedUnit?.let { it.x to it.y }
    val selectedTileState = selectedCoord?.let { (tx, ty) ->
        if (game.mapWidth > 0) game.tiles.getOrNull(ty * game.mapWidth + tx) else null
    }
    val selectedCity = selectedTileState?.cityId?.let { game.cities[it] }
        ?: selectedCoord?.let { (tx, ty) -> game.cities.values.firstOrNull { it.x == tx && it.y == ty } }
    val unitsOnTileCount = selectedCoord?.let { (tx, ty) ->
        game.units.values.count { it.x == tx && it.y == ty }
    } ?: 0
    val selectedUnitOwner = selectedUnit?.let { game.players[it.ownerId] }
    val canFoundCity = CityFoundingHelper.canUnitFoundCity(selectedUnit, game)

    LaunchedEffect(canFoundCity) {
        if (!canFoundCity) {
            showFoundCityDialog = false
        }
    }

    LaunchedEffect(showFoundCityDialog, selectedUnit?.id) {
        if (showFoundCityDialog && selectedUnit != null) {
            onRequestCityNameSuggestion(selectedUnit.id)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Full-bleed Native OpenGL ES 3.0 Voxel Terrain & Units Viewport
        FreecivMapGLView(
            snapshot = sceneSnapshot,
            cameraCommand = uiState.cameraCommand,
            onTileTapped = onTileTapped,
            onCityBillboardsUpdated = { cityBillboards = it },
            modifier = Modifier.fillMaxSize()
        )

        if (cityBillboards.isNotEmpty() && game.cities.isNotEmpty()) {
            CityBillboardsOverlay(
                billboards = cityBillboards,
                game = game,
                selectedCoord = selectedCoord,
                onCityClick = { city ->
                    if (city.ownerId == game.myPlayerId) {
                        onOpenCity(city.id)
                    } else {
                        onTileTapped(city.x, city.y)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(10.dp)
        ) {
            val isLandscape = maxWidth > maxHeight && maxWidth >= 560.dp

            // TOP OVERLAY STACK: Top Banner + Minimap + Toast (no overlap possible)
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TopImperialHudBar(
                    game = game,
                    isLandscape = isLandscape,
                    onOpenTech = onOpenTech,
                    onOpenDiplomacy = onOpenDiplomacy,
                    onOpenConsole = onOpenConsole,
                    onOpenRates = onOpenRates,
                    onOpenMenu = onOpenMenu,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isLandscape) Arrangement.Start else Arrangement.End,
                    verticalAlignment = Alignment.Top
                ) {
                    if (isLandscape && game.mapWidth > 0 && game.mapHeight > 0) {
                        FreecivMinimapCard(
                            game = game,
                            selectedCoord = selectedCoord,
                            onTapCoord = onFocusCoord,
                            onResetCamera = onResetCamera,
                            onZoomIn = onZoomIn,
                            onZoomOut = onZoomOut
                        )
                    }
                    if (!isLandscape && uiState.toastMessage != null) {
                        Box(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            HudToastBanner(uiState.toastMessage)
                        }
                    }
                    if (!isLandscape && game.mapWidth > 0 && game.mapHeight > 0) {
                        FreecivMinimapCard(
                            game = game,
                            selectedCoord = selectedCoord,
                            onTapCoord = onFocusCoord,
                            onResetCamera = onResetCamera,
                            onZoomIn = onZoomIn,
                            onZoomOut = onZoomOut
                        )
                    }
                    if (isLandscape && uiState.toastMessage != null) {
                        Box(modifier = Modifier.padding(start = 10.dp)) {
                            HudToastBanner(uiState.toastMessage)
                        }
                    }
                }
            }

            if (isLandscape) {
                // LANDSCAPE: Bottom-Left Summary & Right Action Rail
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .widthIn(max = 330.dp)
                ) {
                    TileAndUnitSummaryCard(
                        tile = selectedTileState,
                        city = selectedCity,
                        unit = selectedUnit,
                        unitOwnerColorHex = selectedUnitOwner?.colorHex,
                        unitOwnerNation = selectedUnitOwner?.nationName,
                        unitsOnTileCount = unitsOnTileCount,
                        myPlayerId = game.myPlayerId,
                        targetMode = uiState.targetMode,
                        onOpenCity = onOpenCity,
                        onCycleTileUnit = onCycleTileUnit
                    )
                }

                UnitCommandPedestal(
                    unit = selectedUnit,
                    canFoundCity = canFoundCity,
                    tileHasOwnCity = selectedCity != null && selectedCity.ownerId == game.myPlayerId,
                    isMyUnit = selectedUnit != null && selectedUnit.ownerId == game.myPlayerId,
                    targetMode = uiState.targetMode,
                    turnDoneSent = game.turnDoneSent,
                    vertical = true,
                    actions = unitActions,
                    onOpenFoundCity = { showFoundCityDialog = true },
                    onOpenAllActions = { showAllActionsDialog = true },
                    onNextUnit = onNextIdleUnit,
                    onEndTurn = onEndTurn,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .width(230.dp)
                )
            } else {
                // PORTRAIT: Summary + Separated Command Pedestal
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TileAndUnitSummaryCard(
                        tile = selectedTileState,
                        city = selectedCity,
                        unit = selectedUnit,
                        unitOwnerColorHex = selectedUnitOwner?.colorHex,
                        unitOwnerNation = selectedUnitOwner?.nationName,
                        unitsOnTileCount = unitsOnTileCount,
                        myPlayerId = game.myPlayerId,
                        targetMode = uiState.targetMode,
                        onOpenCity = onOpenCity,
                        onCycleTileUnit = onCycleTileUnit
                    )

                    UnitCommandPedestal(
                        unit = selectedUnit,
                        canFoundCity = canFoundCity,
                        tileHasOwnCity = selectedCity != null && selectedCity.ownerId == game.myPlayerId,
                        isMyUnit = selectedUnit != null && selectedUnit.ownerId == game.myPlayerId,
                        targetMode = uiState.targetMode,
                        turnDoneSent = game.turnDoneSent,
                        vertical = false,
                        actions = unitActions,
                        onOpenFoundCity = { showFoundCityDialog = true },
                        onOpenAllActions = { showAllActionsDialog = true },
                        onNextUnit = onNextIdleUnit,
                        onEndTurn = onEndTurn
                    )
                }
            }
        }
    }

    if (showFoundCityDialog && canFoundCity && selectedUnit != null) {
        val suggested = game.cityNameSuggestions[selectedUnit.id]
        val defaultCity = suggested ?: "${player?.nationName ?: "City"} ${game.cities.size + 1}"
        FoundCityDialog(
            defaultName = defaultCity,
            onDismiss = { showFoundCityDialog = false },
            onConfirm = { name ->
                showFoundCityDialog = false
                unitActions.onFoundCity(name)
            }
        )
    }

    if (showAllActionsDialog && selectedUnit != null && selectedUnit.ownerId == game.myPlayerId) {
        AllUnitActionsDialog(
            unit = selectedUnit,
            canFoundCity = canFoundCity,
            actions = unitActions,
            onOpenFoundCity = { showFoundCityDialog = true },
            onOpenAirliftDialog = { showAirliftDialog = true },
            onDismiss = { showAllActionsDialog = false }
        )
    }

    if (showAirliftDialog && selectedUnit != null) {
        val ownCities = game.cities.values
            .filter { it.ownerId == game.myPlayerId && (it.x != selectedUnit.x || it.y != selectedUnit.y) }
            .sortedBy { it.name }
        AirliftCityDialog(
            unit = selectedUnit,
            ownCities = ownCities,
            onSelectCity = { cityId ->
                showAirliftDialog = false
                unitActions.onAirlift(cityId)
            },
            onDismiss = { showAirliftDialog = false }
        )
    }

    val spyTile = uiState.pendingSpyTile
    if (spyTile != null && selectedUnit != null && selectedUnit.ownerId == game.myPlayerId) {
        val tgtCity = game.cities.values.firstOrNull { it.x == spyTile.first && it.y == spyTile.second }
        val tgtUnit = game.units.values.firstOrNull {
            it.x == spyTile.first && it.y == spyTile.second && it.ownerId != game.myPlayerId
        }
        SpyMissionDialog(
            unit = selectedUnit,
            targetX = spyTile.first,
            targetY = spyTile.second,
            targetCityName = tgtCity?.name,
            targetEnemyUnitName = tgtUnit?.typeName,
            onSelectAction = { actionId ->
                unitActions.onSpyAction(actionId, spyTile.first, spyTile.second)
            },
            onDismiss = unitActions.onDismissSpyDialog
        )
    }
}

@Composable
private fun HudToastBanner(text: String) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = TyrianCrimson.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, LaurelGold),
        shadowElevation = 6.dp
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = Color(0xFFFFF8EC),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun TopImperialHudBar(
    game: ClientGameState,
    isLandscape: Boolean,
    onOpenTech: () -> Unit,
    onOpenDiplomacy: () -> Unit,
    onOpenConsole: () -> Unit,
    onOpenRates: () -> Unit,
    onOpenMenu: () -> Unit,
    modifier: Modifier = Modifier
) {
    val player = game.myPlayer
    val techName = player?.researchTechId?.let { game.rulesetTechs[it]?.name } ?: "Research"

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = Color(0xFF6B1016).copy(alpha = 0.95f),
        border = BorderStroke(1.2.dp, LaurelGold),
        shadowElevation = 8.dp
    ) {
        if (isLandscape) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onOpenMenu, modifier = Modifier.testTag("hud_menu_button")) {
                    Icon(Icons.Default.Menu, contentDescription = "Game Menu", tint = Color(0xFFFFF8EC))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "T${game.turn} • ${formatYear(game.year)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFFFFF8EC),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${player?.nationName ?: "Nation"} (${player?.government ?: "Despotism"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = LaurelGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                HudStatPill(
                    icon = Icons.Default.MonetizationOn,
                    text = "${player?.gold ?: 0} Gold",
                    tint = LaurelGold,
                    onClick = onOpenRates,
                    testTag = "hud_rates_button"
                )
                HudStatPill(
                    icon = Icons.Default.Science,
                    text = "$techName (${player?.researchBulbs ?: 0}/${max(1, player?.researchCost ?: 20)})",
                    tint = Color(0xFF90CAF9),
                    onClick = onOpenTech,
                    testTag = "hud_tech_button"
                )
                HudActionIcons(onOpenRates, onOpenDiplomacy, onOpenConsole)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onOpenMenu, modifier = Modifier.testTag("hud_menu_button")) {
                        Icon(Icons.Default.Menu, contentDescription = "Game Menu", tint = Color(0xFFFFF8EC))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "T${game.turn} • ${formatYear(game.year)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFFFF8EC),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${player?.nationName ?: "Nation"} (${player?.government ?: "Despotism"})",
                            style = MaterialTheme.typography.labelSmall,
                            color = LaurelGold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    HudActionIcons(onOpenRates, onOpenDiplomacy, onOpenConsole)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HudStatPill(
                        icon = Icons.Default.MonetizationOn,
                        text = "${player?.gold ?: 0} Gold (${player?.taxRate ?: 30}/${player?.scienceRate ?: 60}/${player?.luxuryRate ?: 10})",
                        tint = LaurelGold,
                        onClick = onOpenRates,
                        testTag = "hud_rates_button"
                    )
                    HudStatPill(
                        icon = Icons.Default.Science,
                        text = "$techName (${player?.researchBulbs ?: 0}/${max(1, player?.researchCost ?: 20)})",
                        tint = Color(0xFF90CAF9),
                        onClick = onOpenTech,
                        testTag = "hud_tech_button",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun HudActionIcons(
    onOpenRates: () -> Unit,
    onOpenDiplomacy: () -> Unit,
    onOpenConsole: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onOpenRates, modifier = Modifier.testTag("hud_rates_icon_button")) {
            Icon(Icons.Default.Tune, contentDescription = "Tax Rates", tint = LaurelGold)
        }
        IconButton(onClick = onOpenDiplomacy, modifier = Modifier.testTag("hud_diplomacy_button")) {
            Icon(Icons.Default.Handshake, contentDescription = "Diplomacy", tint = Color(0xFFFFF8EC))
        }
        IconButton(onClick = onOpenConsole, modifier = Modifier.testTag("hud_console_button")) {
            Icon(Icons.Default.Terminal, contentDescription = "Messages & Console", tint = Color(0xFFFFF8EC))
        }
    }
}

@Composable
private fun HudStatPill(
    icon: ImageVector,
    text: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.Black.copy(alpha = 0.28f),
        border = BorderStroke(1.dp, LaurelGold.copy(alpha = 0.45f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFFFF8EC),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FreecivMinimapCard(
    game: ClientGameState,
    selectedCoord: Pair<Int, Int>?,
    onTapCoord: (Int, Int) -> Unit,
    onResetCamera: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit
) {
    val accent = classicalAccentColor()
    MarbleTabletCard(
        goldBorder = true,
        contentPadding = PaddingValues(6.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val mapW = max(1, game.mapWidth)
            val mapH = max(1, game.mapHeight)
            val isIso = MapTopology.isIsometric(game.topologyId)
            val ntlW = if (isIso) mapW * 2 else mapW
            val ntlH = mapH

            Canvas(
                modifier = Modifier
                    .size(width = 112.dp, height = 84.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .border(1.dp, BurnishedGold.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .pointerInput(mapW, mapH, game.topologyId) {
                        detectTapGestures { offset ->
                            val ntlX = ((offset.x / size.width) * ntlW).toInt()
                            val ntlY = ((offset.y / size.height) * ntlH).toInt()
                            val (tx, ty) = MapTopology.naturalToNative(ntlX, ntlY, mapW, mapH, game.topologyId)
                            onTapCoord(tx, ty)
                        }
                    }
                    .testTag("world_minimap_canvas")
            ) {
                drawRect(Color(0xFF0E141C))
                val cw = size.width / ntlW
                val ch = size.height / ntlH
                val tileW = if (isIso) cw * 2f + 0.5f else cw + 0.5f

                for (tile in game.tiles) {
                    if (tile.visibility == TileVisibility.UNEXPLORED) continue
                    val (nx, ny) = MapTopology.nativeToNatural(tile.x, tile.y, game.topologyId)
                    val base = Color(tile.visualTile.badgeColorHex)
                    val c = if (tile.visibility == TileVisibility.FOGGED) base.copy(alpha = 0.45f) else base
                    drawRect(
                        color = c,
                        topLeft = Offset(nx * cw, ny * ch),
                        size = Size(tileW, ch + 0.5f)
                    )
                }
                for (city in game.cities.values) {
                    val (nx, ny) = MapTopology.nativeToNatural(city.x, city.y, game.topologyId)
                    val rgb = game.players[city.ownerId]?.colorHex ?: 0xD4AF37
                    val c = Color(rgb or 0xFF000000.toInt())
                    drawCircle(
                        color = c,
                        radius = max(2.8f, ch * 0.9f),
                        center = Offset((nx + if (isIso) 1f else 0.5f) * cw, (ny + 0.5f) * ch)
                    )
                }
                selectedCoord?.let { (sx, sy) ->
                    val (nx, ny) = MapTopology.nativeToNatural(sx, sy, game.topologyId)
                    drawRect(
                        color = Color.White,
                        topLeft = Offset(nx * cw - 2f, ny * ch - 2f),
                        size = Size(max(4f, tileW + 3f), max(4f, ch + 3f)),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onZoomOut,
                    modifier = Modifier.size(48.dp).testTag("zoom_out_button")
                ) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out", tint = accent, modifier = Modifier.size(20.dp))
                }
                IconButton(
                    onClick = onZoomIn,
                    modifier = Modifier.size(48.dp).testTag("zoom_in_button")
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In", tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onResetCamera)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
                    .testTag("reset_camera_button")
            ) {
                Icon(Icons.Default.CenterFocusStrong, contentDescription = "Reset Camera", tint = accent, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset View", style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TileAndUnitSummaryCard(
    tile: MapTileState?,
    city: ClientCity?,
    unit: ClientUnit?,
    unitOwnerColorHex: Int?,
    unitOwnerNation: String?,
    unitsOnTileCount: Int,
    myPlayerId: Int,
    targetMode: UnitTargetMode,
    onOpenCity: (Int) -> Unit,
    onCycleTileUnit: () -> Unit
) {
    if (tile == null && unit == null && city == null) return
    val accent = classicalAccentColor()
    MarbleTabletCard(
        modifier = Modifier.fillMaxWidth(),
        goldBorder = targetMode != UnitTargetMode.NONE || unit != null,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (unit != null) {
                    val statusTag = when {
                        unit.order != UnitOrderType.IDLE -> " • ${unit.order.label}"
                        unit.movesLeft <= 0 -> " • Tired"
                        else -> ""
                    }
                    val flagColor = Color((unitOwnerColorHex ?: 0xC62828) or 0xFF000000.toInt())
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = flagColor.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, flagColor)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = unitOwnerNation ?: "Unit Nation Flag",
                                tint = flagColor,
                                modifier = Modifier.padding(2.dp).size(14.dp)
                            )
                        }
                        Text(
                            text = "${unit.typeName} (${unit.movesLeft}/${unit.maxMoves} MV • HP ${unit.hp}/${unit.maxHp}$statusTag)",
                            style = MaterialTheme.typography.titleSmall,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (tile != null) {
                    val tileDesc = if (tile.visibility == TileVisibility.UNEXPLORED) {
                        "(${tile.x},${tile.y}) Unexplored"
                    } else {
                        val extrasText = if (tile.extras.isEmpty()) "" else " • " + tile.extras.joinToString(", ") { it.displayName }
                        "(${tile.x},${tile.y}) ${tile.terrainName} [${tile.foodYield}/${tile.shieldYield}/${tile.tradeYield}]$extrasText"
                    }
                    Text(
                        text = tileDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (targetMode != UnitTargetMode.NONE) {
                    Text(
                        targetMode.prompt,
                        style = MaterialTheme.typography.labelSmall,
                        color = YieldGoldColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (unitsOnTileCount > 1) {
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = onCycleTileUnit,
                    modifier = Modifier.size(48.dp).testTag("cycle_tile_unit_button")
                ) {
                    Icon(
                        Icons.Default.SwapHoriz,
                        contentDescription = "Cycle stacked units ($unitsOnTileCount)",
                        tint = accent
                    )
                }
            }
            if (city != null && city.ownerId == myPlayerId) {
                Spacer(Modifier.width(6.dp))
                ImperialCrimsonButton(
                    text = "${city.name} (${city.size})",
                    onClick = { onOpenCity(city.id) },
                    icon = Icons.Default.AccountBalance,
                    modifier = Modifier.testTag("open_selected_city_button")
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitCommandPedestal(
    unit: ClientUnit?,
    canFoundCity: Boolean,
    tileHasOwnCity: Boolean,
    isMyUnit: Boolean,
    targetMode: UnitTargetMode,
    turnDoneSent: Boolean,
    vertical: Boolean,
    actions: UnitActionCallbacks,
    onOpenFoundCity: () -> Unit,
    onOpenAllActions: () -> Unit,
    onNextUnit: () -> Unit,
    onEndTurn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visual = unit?.visualId
    val isSettler = visual == VoxelUnitId.SETTLERS
    val isWorker = visual == VoxelUnitId.SETTLERS ||
        visual == VoxelUnitId.WORKERS ||
        visual == VoxelUnitId.ENGINEERS
    val isDiplomat = visual == VoxelUnitId.DIPLOMAT || visual == VoxelUnitId.SPY
    val isTrade = visual == VoxelUnitId.CARAVAN || visual == VoxelUnitId.FREIGHT
    val isExplorer = visual == VoxelUnitId.EXPLORER
    val isArtilleryOrAir = visual == VoxelUnitId.CATAPULT ||
        visual == VoxelUnitId.CANNON ||
        visual == VoxelUnitId.ARTILLERY ||
        visual == VoxelUnitId.HOWITZER ||
        visual?.domain == UnitDomain.AIR ||
        visual?.domain == UnitDomain.SEA
    val isTransport = visual == VoxelUnitId.TRIREME ||
        visual == VoxelUnitId.CARAVEL ||
        visual == VoxelUnitId.GALLEON ||
        visual == VoxelUnitId.TRANSPORT
    val isNuke = visual == VoxelUnitId.NUCLEAR
    val isBusy = unit != null && unit.order != UnitOrderType.IDLE

    MarbleTabletCard(
        modifier = modifier,
        goldBorder = true,
        contentPadding = PaddingValues(8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (isMyUnit) {
                val actionFlowModifier = if (vertical) {
                    Modifier.fillMaxWidth().heightIn(max = 260.dp).verticalScroll(rememberScrollState())
                } else {
                    Modifier.fillMaxWidth().heightIn(max = 128.dp).verticalScroll(rememberScrollState())
                }
                FlowRow(
                    modifier = actionFlowModifier,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PedestalActionChip(
                        Icons.AutoMirrored.Filled.DirectionsWalk,
                        if (targetMode == UnitTargetMode.MOVE) "Cancel" else "Move",
                        targetMode == UnitTargetMode.MOVE,
                        { actions.onToggleTargetMode(UnitTargetMode.MOVE) },
                        "unit_move_button"
                    )
                    if (isBusy) {
                        PedestalActionChip(Icons.Default.Refresh, "Wake", false, actions.onWake, "unit_wake_button")
                    } else {
                        PedestalActionChip(Icons.Default.Explore, "Explore", false, actions.onAutoExplore, "unit_explore_button")
                    }
                    if (canFoundCity) {
                        PedestalActionChip(Icons.Default.AccountBalance, "Found City", false, onOpenFoundCity, "unit_found_city_button")
                    }
                    if (isSettler && tileHasOwnCity) {
                        PedestalActionChip(Icons.Default.PersonAdd, "Join City", false, actions.onJoinCity, "unit_join_city_button")
                    }
                    if (isWorker) {
                        PedestalActionChip(Icons.Default.AddRoad, "Road", false, actions.onBuildRoad, "unit_road_button")
                        PedestalActionChip(Icons.Default.Agriculture, "Irrigate", false, actions.onBuildIrrigation, "unit_irrigate_button")
                        PedestalActionChip(Icons.Default.Construction, "Mine", false, actions.onBuildMine, "unit_mine_button")
                        PedestalActionChip(Icons.Default.AutoFixHigh, "Auto-Work", false, actions.onAutoWorker, "unit_autowork_button")
                    }
                    if (isDiplomat) {
                        PedestalActionChip(
                            Icons.Default.Psychology,
                            if (targetMode == UnitTargetMode.DIPLOMAT_ACTION) "Cancel" else "Spy Ops",
                            targetMode == UnitTargetMode.DIPLOMAT_ACTION,
                            actions.onOpenSpyDialog,
                            "unit_spy_button"
                        )
                        PedestalActionChip(
                            Icons.Default.Handshake,
                            "Embassy",
                            false,
                            { actions.onSpyAction(FreecivActionIds.ESTABLISH_EMBASSY, unit.x, unit.y) },
                            "unit_embassy_button"
                        )
                    }
                    if (isTrade) {
                        PedestalActionChip(Icons.Default.LocalShipping, "Trade", false, actions.onTradeRoute, "unit_trade_button")
                        PedestalActionChip(Icons.Default.Storefront, "Market", false, actions.onMarketplace, "unit_market_button")
                        PedestalActionChip(Icons.Default.AutoAwesome, "Wonder", false, actions.onHelpWonder, "unit_wonder_button")
                    }
                    if (!isWorker && !isDiplomat && !isTrade && !isExplorer) {
                        PedestalActionChip(
                            Icons.Default.GpsFixed,
                            if (targetMode == UnitTargetMode.ATTACK) "Cancel" else "Attack",
                            targetMode == UnitTargetMode.ATTACK,
                            { actions.onToggleTargetMode(UnitTargetMode.ATTACK) },
                            "unit_attack_button"
                        )
                    }
                    if (isArtilleryOrAir) {
                        PedestalActionChip(
                            Icons.Default.Bolt,
                            if (targetMode == UnitTargetMode.BOMBARD) "Cancel" else "Bombard",
                            targetMode == UnitTargetMode.BOMBARD,
                            { actions.onToggleTargetMode(UnitTargetMode.BOMBARD) },
                            "unit_bombard_button"
                        )
                    }
                    if (visual == VoxelUnitId.PARATROOPERS) {
                        PedestalActionChip(
                            Icons.Default.FlightLand,
                            if (targetMode == UnitTargetMode.PARADROP) "Cancel" else "Paradrop",
                            targetMode == UnitTargetMode.PARADROP,
                            { actions.onToggleTargetMode(UnitTargetMode.PARADROP) },
                            "unit_paradrop_button"
                        )
                    }
                    if (isNuke) {
                        PedestalActionChip(
                            Icons.Default.Warning,
                            if (targetMode == UnitTargetMode.NUKE) "Cancel" else "Nuke",
                            targetMode == UnitTargetMode.NUKE,
                            { actions.onToggleTargetMode(UnitTargetMode.NUKE) },
                            "unit_nuke_button"
                        )
                    }
                    if (isTransport) {
                        PedestalActionChip(Icons.Default.DirectionsBoat, "Unload", false, actions.onUnloadCargo, "unit_unload_button")
                    }
                    PedestalActionChip(Icons.Default.Security, "Fortify", false, actions.onFortify, "unit_fortify_button")
                    PedestalActionChip(Icons.Default.Visibility, "Sentry", false, actions.onSentry, "unit_sentry_button")
                    PedestalActionChip(Icons.Default.DeleteForever, "Disband", false, actions.onDisbandUnit, "unit_disband_button")
                    PedestalActionChip(Icons.Default.MoreHoriz, "All Actions", false, onOpenAllActions, "unit_all_actions_button")
                }

                ClassicalDivider()
            }

            // Dedicated non-overlapping footer bar for Next Unit & End Turn
            if (vertical) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MarbleOutlineButton(
                        text = "Next Unit",
                        onClick = onNextUnit,
                        icon = Icons.Default.SkipNext,
                        modifier = Modifier.fillMaxWidth().testTag("unit_next_button")
                    )
                    ImperialCrimsonButton(
                        text = if (turnDoneSent) "Waiting..." else "End Turn",
                        onClick = onEndTurn,
                        icon = Icons.Default.Check,
                        enabled = !turnDoneSent,
                        modifier = Modifier.fillMaxWidth().testTag("end_turn_button")
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MarbleOutlineButton(
                        text = "Next Unit",
                        onClick = onNextUnit,
                        icon = Icons.Default.SkipNext,
                        modifier = Modifier.weight(1f).testTag("unit_next_button")
                    )
                    ImperialCrimsonButton(
                        text = if (turnDoneSent) "Waiting..." else "End Turn",
                        onClick = onEndTurn,
                        icon = Icons.Default.Check,
                        enabled = !turnDoneSent,
                        modifier = Modifier.weight(1f).testTag("end_turn_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun PedestalActionChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val accent = classicalAccentColor()
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (active) TyrianCrimson else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (active) LaurelGold else MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (active) LaurelGold else accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) Color(0xFFFFF8EC) else MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

internal data class CityBillboardStats(
    val name: String,
    val size: Int,
    val nationColorHex: Int,
    val nationName: String,
    val isOwnCity: Boolean,
    val showDetailedStats: Boolean,
    val isCapital: Boolean,
    val hasWalls: Boolean,
    val inDisorder: Boolean,
    val productionText: String,
    val productionTurnsText: String,
    val productionProgress: Float,
    val foodSurplusText: String,
    val growthText: String,
    val isStarving: Boolean,
    val isGrowing: Boolean,
    val shieldSurplusText: String,
    val tradeText: String
)

internal object CityBillboardFormatter {
    fun buildStats(city: ClientCity, game: ClientGameState): CityBillboardStats {
        val owner = game.players[city.ownerId]
        val isOwn = city.ownerId == game.myPlayerId
        val showDetails = isOwn || !city.isShortInfo
        val buildingNames = city.buildings.mapNotNull { id ->
            game.rulesetBuildings[id]?.name?.trim()?.lowercase()
        }.toSet()
        val isCapital = "palace" in buildingNames
        val hasWalls = "city walls" in buildingNames || "great wall" in buildingNames

        val turns = city.turnsToBuild()
        val turnsText = when {
            turns == null -> "∞"
            turns == 0 -> "Done"
            else -> "${turns}t"
        }
        val progress = if (city.prodCost > 0) {
            (city.shieldStock.toFloat() / city.prodCost.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        val foodSign = if (city.surplusFood > 0) "+" else ""
        val shieldSign = if (city.surplusShields > 0) "+" else ""
        val growTurns = city.turnsToGrow()
        val growthText = when {
            city.surplusFood < 0 -> "!"
            growTurns != null -> "${growTurns}t"
            else -> "—"
        }

        return CityBillboardStats(
            name = city.name,
            size = city.size,
            nationColorHex = owner?.colorHex ?: 0xD4AF37,
            nationName = owner?.nationName ?: "Empire",
            isOwnCity = isOwn,
            showDetailedStats = showDetails,
            isCapital = isCapital,
            hasWalls = hasWalls,
            inDisorder = showDetails && city.isInDisorder(),
            productionText = city.prodName.ifBlank { "Wealth" },
            productionTurnsText = turnsText,
            productionProgress = progress,
            foodSurplusText = "${foodSign}${city.surplusFood}F",
            growthText = growthText,
            isStarving = city.surplusFood < 0,
            isGrowing = city.surplusFood > 0,
            shieldSurplusText = "${shieldSign}${city.surplusShields}S",
            tradeText = "${city.tradeTotal}T"
        )
    }
}

@Composable
private fun CityBillboardsOverlay(
    billboards: List<ProjectedCityBillboard>,
    game: ClientGameState,
    selectedCoord: Pair<Int, Int>?,
    onCityClick: (ClientCity) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeItems = remember(billboards, game.cities) {
        billboards.mapNotNull { proj ->
            val city = game.cities[proj.cityId] ?: return@mapNotNull null
            proj to city
        }
    }
    if (activeItems.isEmpty()) return

    Layout(
        modifier = modifier.clipToBounds(),
        content = {
            for ((proj, city) in activeItems) {
                key(city.id) {
                    val stats = remember(
                        city,
                        game.myPlayerId,
                        game.players[city.ownerId],
                        game.rulesetBuildings
                    ) {
                        CityBillboardFormatter.buildStats(city, game)
                    }
                    val isSelected = selectedCoord != null &&
                        selectedCoord.first == city.x &&
                        selectedCoord.second == city.y

                    CityBillboardCard(
                        stats = stats,
                        isSelected = isSelected,
                        onClick = { onCityClick(city) },
                        modifier = Modifier
                            .graphicsLayer {
                                scaleX = proj.scale
                                scaleY = proj.scale
                                transformOrigin = TransformOrigin(0.5f, 1f)
                            }
                            .testTag("city_billboard_${city.id}")
                    )
                }
            }
        }
    ) { measurables, constraints ->
        val childConstraints = Constraints(
            minWidth = 0,
            maxWidth = constraints.maxWidth,
            minHeight = 0,
            maxHeight = constraints.maxHeight
        )
        val placeables = measurables.map { it.measure(childConstraints) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            for (i in placeables.indices) {
                val placeable = placeables[i]
                val proj = activeItems[i].first
                val x = proj.screenX.roundToInt() - placeable.width / 2
                val y = proj.screenY.roundToInt() - placeable.height
                if (x + placeable.width >= 0 &&
                    x <= constraints.maxWidth &&
                    y + placeable.height >= 0 &&
                    y <= constraints.maxHeight
                ) {
                    placeable.place(x, y)
                }
            }
        }
    }
}

@Composable
private fun CityBillboardCard(
    stats: CityBillboardStats,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val nationColor = Color(stats.nationColorHex or 0xFF000000.toInt())
    val popTextColor = if (nationColor.luminance() > 0.48f) Color(0xFF1A1412) else Color(0xFFFFF8EC)
    val borderColor = when {
        stats.inDisorder -> Color(0xFFFF5252)
        isSelected -> LaurelGold
        stats.isCapital -> LaurelGold.copy(alpha = 0.92f)
        else -> BurnishedGold.copy(alpha = 0.78f)
    }
    val borderWidth = if (isSelected || stats.inDisorder) 1.5.dp else 1.dp
    val plaqueColor = Color(0xEC1A1614)

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = plaqueColor,
            border = BorderStroke(borderWidth, borderColor),
            shadowElevation = 6.dp,
            modifier = Modifier.widthIn(min = 104.dp, max = 166.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(nationColor)
                            .border(0.75.dp, Color(0x99FFF8EC), RoundedCornerShape(4.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stats.size.toString(),
                            color = popTextColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                    Text(
                        text = stats.name,
                        color = Color(0xFFFFF8EC),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (stats.isCapital) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Capital",
                            tint = LaurelGold,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (stats.hasWalls) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Walled City",
                            tint = Color(0xFFCFD8DC),
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    if (stats.inDisorder) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Civil Disorder",
                            tint = Color(0xFFFF6E6E),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }

                if (stats.showDetailedStats) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stats.productionText,
                            color = Color(0xFFE6DDD0),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stats.productionTurnsText,
                            color = LaurelGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(Color(0x3DFFFFFF))
                    ) {
                        if (stats.productionProgress > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(stats.productionProgress)
                                    .height(3.dp)
                                    .background(LaurelGold)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val foodColor = when {
                            stats.isStarving -> Color(0xFFFF8A80)
                            stats.isGrowing -> Color(0xFF81C784)
                            else -> Color(0xFFD7CCC8)
                        }
                        Text(
                            text = "${stats.foodSurplusText} (${stats.growthText})",
                            color = foodColor,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = stats.shieldSurplusText,
                            color = Color(0xFFFFCC80),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        Text(
                            text = stats.tradeText,
                            color = Color(0xFF81D4FA),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                } else {
                    Text(
                        text = stats.nationName,
                        color = Color(0xFFD7CCC8),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Canvas(modifier = Modifier.size(width = 12.dp, height = 6.dp)) {
            val fillPath = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width * 0.5f, size.height)
                close()
            }
            drawPath(path = fillPath, color = plaqueColor)
            val edgePath = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width * 0.5f, size.height)
                lineTo(size.width, 0f)
            }
            drawPath(path = edgePath, color = borderColor, style = Stroke(width = 2.2f))
        }
    }
}
