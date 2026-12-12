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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.freeciv.data.LocalSaveEntity
import com.example.freeciv.model.ConnectionPhase
import com.example.freeciv.model.ProtocolType
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.LaurelGold
import com.example.ui.theme.TyrianCrimson
import com.example.ui.theme.YieldFoodGreen
import com.example.ui.theme.classicalAccentColor
import com.example.voxel.CameraCommand
import com.example.voxel.FreecivMapGLView
import com.example.voxel.VoxelSceneSnapshot
import kotlin.math.roundToInt

@Composable
fun LobbyScreen(
    uiState: FreecivUiState,
    sceneSnapshot: VoxelSceneSnapshot,
    onLaunchSolo: (SoloLaunchConfig, LocalSaveEntity?) -> Unit,
    onConnectRemote: (String, Int, String, ProtocolType, String, Boolean) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onRefreshMetaserver: () -> Unit,
    onOpenAssetViewer: () -> Unit,
    onSetReady: (Boolean) -> Unit,
    onSelectLobbyNation: (Int, String, Boolean, Int) -> Unit,
    onStartEmbeddedGame: () -> Unit,
    onOpenConsole: () -> Unit,
    onDisconnect: () -> Unit,
    onEnterWorldMap: () -> Unit,
    onCameraCommand: CameraCommand?
) {
    var soloConfig by remember { mutableStateOf(SoloLaunchConfig()) }
    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Single Player, 1 = Multiplayer
    var showAdvancedConfig by remember { mutableStateOf(false) }
    var showSoloNationPicker by remember { mutableStateOf(false) }
    var showLobbyNationPicker by remember { mutableStateOf(false) }

    var remoteHost by rememberSaveable { mutableStateOf("play.freeciv.org") }
    var remotePort by rememberSaveable { mutableStateOf("5556") }
    var remoteWsPath by rememberSaveable { mutableStateOf("/civsocket") }
    var remotePlayer by rememberSaveable { mutableStateOf("Player") }
    var remoteProtocol by rememberSaveable { mutableStateOf(ProtocolType.STANDARD_TCP_3_2) }

    LaunchedEffect(activeTab) {
        if (activeTab == 1 && uiState.metaservers.isEmpty() && !uiState.isLoadingMetaserver) {
            onRefreshMetaserver()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Live rotating 3D Isometric Voxel World Diorama behind the Lobby
        FreecivMapGLView(
            snapshot = sceneSnapshot,
            cameraCommand = onCameraCommand,
            onTileTapped = { _, _ -> },
            modifier = Modifier.fillMaxSize()
        )

        // Subtle marble-tinted vignette over the live 3D scene for crisp text contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.56f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.84f)
                        )
                    )
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val isWide = maxWidth >= 700.dp
            val scrollState = rememberScrollState()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Banner
                MarbleTabletCard(
                    modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                    goldBorder = true,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    CrimsonImperialBanner(
                        title = "Freeciv 3D",
                        subtitle = "Freeciv 3.2.7 Engine  •  OpenGL ES Voxel Client",
                        icon = Icons.Default.AccountBalance,
                        trailing = {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = LaurelGold.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, LaurelGold),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable(onClick = onOpenAssetViewer)
                                    .testTag("open_voxel_codex_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Default.ViewInAr,
                                        contentDescription = "Open 3D Asset Viewer",
                                        tint = LaurelGold,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "3D Assets",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color(0xFFFFF8EC)
                                    )
                                }
                            }
                        }
                    )

                    // Connection Status / Pregame Lobby Banner
                    val phase = uiState.game.connectionPhase
                    if (phase != ConnectionPhase.DISCONNECTED) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (phase == ConnectionPhase.STARTING_LOCAL_SERVER || phase == ConnectionPhase.CONNECTING) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.5.dp,
                                            color = classicalAccentColor()
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (phase == ConnectionPhase.ERROR) MaterialTheme.colorScheme.error
                                                    else YieldFoodGreen
                                                )
                                        )
                                        Spacer(Modifier.width(10.dp))
                                    }
                                    Column {
                                        Text(
                                            text = uiState.game.statusBanner,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${uiState.game.activeProtocol.label}  •  ${uiState.game.connectedHost}:${uiState.game.connectedPort}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    IconButton(
                                        onClick = onOpenConsole,
                                        modifier = Modifier.testTag("forum_console_button")
                                    ) {
                                        Icon(Icons.Default.Terminal, contentDescription = "Messages & Console")
                                    }
                                    IconButton(
                                        onClick = onDisconnect,
                                        modifier = Modifier.testTag("forum_disconnect_button")
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Disconnect", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }

                            if (phase == ConnectionPhase.PREGAME_LOBBY) {
                                Spacer(Modifier.height(10.dp))
                                ClassicalDivider()
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "PREGAME LOBBY (${uiState.game.players.size} Players)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = classicalAccentColor()
                                )
                                Spacer(Modifier.height(6.dp))
                                uiState.game.players.values.sortedBy { it.id }.forEach { p ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(p.colorHex or 0xFF000000.toInt()))
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = if (p.id == uiState.game.myPlayerId) "${p.name} (You • ${p.nationName})"
                                                else "${p.name} (${p.nationName})",
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                        Text(
                                            text = if (p.isReady) "READY" else if (!p.isHuman) "AI" else "NOT READY",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (p.isReady) YieldFoodGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                val amReady = uiState.game.myPlayer?.isReady == true
                                val hasPlayerSlot = uiState.game.myPlayerId >= 0
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    ImperialCrimsonButton(
                                        text = if (amReady) "Ready ✓" else "Ready",
                                        onClick = { onSetReady(!amReady) },
                                        icon = Icons.Default.CheckCircle,
                                        enabled = hasPlayerSlot,
                                        modifier = Modifier.testTag("pregame_ready_button")
                                    )
                                    MarbleOutlineButton(
                                        text = "Pick Nation",
                                        onClick = { showLobbyNationPicker = true },
                                        icon = Icons.Default.Flag,
                                        enabled = hasPlayerSlot && uiState.game.rulesetNations.isNotEmpty(),
                                        modifier = Modifier.testTag("pregame_pick_nation_button")
                                    )
                                    if (uiState.isEmbeddedServerRunning) {
                                        ImperialCrimsonButton(
                                            text = "Start Game",
                                            onClick = onStartEmbeddedGame,
                                            icon = Icons.Default.PlayArrow,
                                            modifier = Modifier.testTag("pregame_start_game_button")
                                        )
                                    }
                                    if (uiState.game.mapWidth > 0) {
                                        MarbleOutlineButton(
                                            text = "Open Map",
                                            onClick = onEnterWorldMap,
                                            icon = Icons.Default.Public,
                                            modifier = Modifier.testTag("enter_world_button")
                                        )
                                    }
                                }
                            } else if (phase == ConnectionPhase.RUNNING && uiState.game.mapWidth > 0) {
                                Spacer(Modifier.height(10.dp))
                                ImperialCrimsonButton(
                                    text = "Resume Game (Turn ${uiState.game.turn})",
                                    onClick = onEnterWorldMap,
                                    icon = Icons.Default.PlayArrow,
                                    modifier = Modifier.fillMaxWidth().testTag("resume_campaign_button")
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                if (isWide) {
                    Row(
                        modifier = Modifier.widthIn(max = 980.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            SinglePlayerCard(
                                config = soloConfig,
                                onConfigChange = { soloConfig = it },
                                localSaves = uiState.localSaves,
                                isBusy = uiState.game.connectionPhase == ConnectionPhase.STARTING_LOCAL_SERVER,
                                onOpenNationPicker = { showSoloNationPicker = true },
                                onOpenAdvancedConfig = { showAdvancedConfig = true },
                                onLaunchSolo = onLaunchSolo
                            )
                        }
                        Box(modifier = Modifier.weight(1.1f)) {
                            MultiplayerLobbyCard(
                                host = remoteHost,
                                onHostChange = { remoteHost = it },
                                port = remotePort,
                                onPortChange = { remotePort = it },
                                wsPath = remoteWsPath,
                                onWsPathChange = { remoteWsPath = it },
                                player = remotePlayer,
                                onPlayerChange = { remotePlayer = it },
                                protocol = remoteProtocol,
                                onProtocolChange = {
                                    remoteProtocol = it
                                    if (it == ProtocolType.STANDARD_TCP_3_2 && (remotePort == "443" || remotePort == "80")) {
                                        remotePort = "5556"
                                    } else if (it == ProtocolType.FREECIV_WEB_WS && remotePort == "5556") {
                                        remotePort = "443"
                                    }
                                },
                                uiState = uiState,
                                onConnectRemote = onConnectRemote,
                                onDeleteBookmark = onDeleteBookmark,
                                onRefreshMetaserver = onRefreshMetaserver
                            )
                        }
                    }
                } else {
                    MarbleTabletCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        TabRow(
                            selectedTabIndex = activeTab,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = classicalAccentColor(),
                            indicator = { positions ->
                                TabRowDefaults.SecondaryIndicator(
                                    modifier = Modifier.tabIndicatorOffset(positions[activeTab]),
                                    color = BurnishedGold,
                                    height = 3.dp
                                )
                            }
                        ) {
                            Tab(
                                selected = activeTab == 0,
                                onClick = { activeTab = 0 },
                                text = { Text("Single Player") },
                                icon = { Icon(Icons.Default.Explore, contentDescription = null) },
                                modifier = Modifier.testTag("tab_solo_campaign")
                            )
                            Tab(
                                selected = activeTab == 1,
                                onClick = { activeTab = 1 },
                                text = { Text("Multiplayer") },
                                icon = { Icon(Icons.Default.Language, contentDescription = null) },
                                modifier = Modifier.testTag("tab_multiplayer")
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    if (activeTab == 0) {
                        SinglePlayerCard(
                            config = soloConfig,
                            onConfigChange = { soloConfig = it },
                            localSaves = uiState.localSaves,
                            isBusy = uiState.game.connectionPhase == ConnectionPhase.STARTING_LOCAL_SERVER,
                            onOpenNationPicker = { showSoloNationPicker = true },
                            onOpenAdvancedConfig = { showAdvancedConfig = true },
                            onLaunchSolo = onLaunchSolo
                        )
                    } else {
                        MultiplayerLobbyCard(
                            host = remoteHost,
                            onHostChange = { remoteHost = it },
                            port = remotePort,
                            onPortChange = { remotePort = it },
                            wsPath = remoteWsPath,
                            onWsPathChange = { remoteWsPath = it },
                            player = remotePlayer,
                            onPlayerChange = { remotePlayer = it },
                            protocol = remoteProtocol,
                            onProtocolChange = {
                                remoteProtocol = it
                                if (it == ProtocolType.STANDARD_TCP_3_2 && (remotePort == "443" || remotePort == "80")) {
                                    remotePort = "5556"
                                } else if (it == ProtocolType.FREECIV_WEB_WS && remotePort == "5556") {
                                    remotePort = "443"
                                }
                            },
                            uiState = uiState,
                            onConnectRemote = onConnectRemote,
                            onDeleteBookmark = onDeleteBookmark,
                            onRefreshMetaserver = onRefreshMetaserver
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
            }
        }

        if (showAdvancedConfig) {
            AdvancedGameConfigDialog(
                initialConfig = soloConfig,
                onDismiss = { showAdvancedConfig = false },
                onApply = { updated ->
                    soloConfig = updated
                    showAdvancedConfig = false
                }
            )
        }

        if (showSoloNationPicker) {
            NationPickerDialog(
                title = "Choose Nation",
                subtitle = "Select your starting civilization and leader",
                catalogNations = uiState.catalogNations,
                liveNations = emptyMap(),
                liveStyles = emptyMap(),
                livePlayers = emptyMap(),
                myPlayerId = -1,
                initialNationRuleName = soloConfig.preferredNationRuleName,
                initialLeaderName = soloConfig.preferredLeaderName,
                initialIsMale = soloConfig.preferredLeaderIsMale,
                initialStyleName = soloConfig.preferredStyleName,
                coreOnlyDefault = soloConfig.nationset == SoloNationsetMode.CORE,
                onDismiss = { showSoloNationPicker = false },
                onConfirmSelection = { _, ruleName, displayName, leaderName, isMale, _, styleName ->
                    soloConfig = soloConfig.copy(
                        preferredNationRuleName = ruleName,
                        preferredNationDisplay = displayName,
                        preferredLeaderName = leaderName,
                        preferredLeaderIsMale = isMale,
                        preferredStyleName = styleName
                    )
                    showSoloNationPicker = false
                }
            )
        }

        if (showLobbyNationPicker) {
            val myPlayer = uiState.game.myPlayer
            NationPickerDialog(
                title = "Select Nation",
                subtitle = "Live server nations synchronized from ruleset",
                catalogNations = uiState.catalogNations,
                liveNations = uiState.game.rulesetNations,
                liveStyles = uiState.game.rulesetStyles,
                livePlayers = uiState.game.players,
                myPlayerId = uiState.game.myPlayerId,
                initialNationRuleName = "",
                initialNationId = myPlayer?.nationId ?: -1,
                initialLeaderName = myPlayer?.name ?: "",
                initialIsMale = true,
                initialStyleId = myPlayer?.styleId ?: 0,
                onDismiss = { showLobbyNationPicker = false },
                onConfirmSelection = { nationId, _, _, leaderName, isMale, styleId, _ ->
                    onSelectLobbyNation(nationId, leaderName, isMale, styleId)
                    showLobbyNationPicker = false
                }
            )
        }
    }
}

@Composable
private fun SinglePlayerCard(
    config: SoloLaunchConfig,
    onConfigChange: (SoloLaunchConfig) -> Unit,
    localSaves: List<LocalSaveEntity>,
    isBusy: Boolean,
    onOpenNationPicker: () -> Unit,
    onOpenAdvancedConfig: () -> Unit,
    onLaunchSolo: (SoloLaunchConfig, LocalSaveEntity?) -> Unit
) {
    val rulesets = listOf("civ2civ3", "classic", "sandbox", "multiplayer")
    val difficulties = listOf("novice", "easy", "normal", "hard")

    MarbleTabletCard(modifier = Modifier.fillMaxWidth(), goldBorder = true) {
        Text("LOCAL FREECIV 3.2.7 SERVER", style = MaterialTheme.typography.titleMedium, color = classicalAccentColor())
        Text(
            "Runs the upstream Freeciv C server locally with AI players and standard rulesets.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = config.playerName,
            onValueChange = { onConfigChange(config.copy(playerName = it)) },
            label = { Text("Player Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("solo_player_name_input")
        )

        Spacer(Modifier.height(10.dp))
        Text("Ruleset", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rulesets.forEach { rs ->
                FilterChip(
                    selected = config.ruleset == rs,
                    onClick = { onConfigChange(config.copy(ruleset = rs)) },
                    label = { Text(rs) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TyrianCrimson,
                        selectedLabelColor = Color(0xFFFFF8EC)
                    ),
                    modifier = Modifier.testTag("ruleset_chip_$rs")
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("AI Skill Level", style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            difficulties.forEach { diff ->
                FilterChip(
                    selected = config.aiDifficulty == diff,
                    onClick = { onConfigChange(config.copy(aiDifficulty = diff)) },
                    label = { Text(diff.replaceFirstChar { it.uppercase() }) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TyrianCrimson,
                        selectedLabelColor = Color(0xFFFFF8EC)
                    ),
                    modifier = Modifier.testTag("difficulty_chip_$diff")
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("AI Players: ${config.aiCount}", style = MaterialTheme.typography.labelLarge)
            Text("Map Size: ${config.mapSizeKb * 1000} tiles", style = MaterialTheme.typography.labelLarge)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Slider(
                value = config.aiCount.toFloat(),
                onValueChange = { onConfigChange(config.copy(aiCount = it.roundToInt().coerceIn(1, 11))) },
                valueRange = 1f..11f,
                steps = 9,
                colors = SliderDefaults.colors(thumbColor = BurnishedGold, activeTrackColor = TyrianCrimson),
                modifier = Modifier.weight(1f).testTag("ai_count_slider")
            )
            Slider(
                value = config.mapSizeKb.toFloat(),
                onValueChange = { onConfigChange(config.copy(mapSizeKb = it.roundToInt().coerceIn(1, 6))) },
                valueRange = 1f..6f,
                steps = 4,
                colors = SliderDefaults.colors(thumbColor = BurnishedGold, activeTrackColor = TyrianCrimson),
                modifier = Modifier.weight(1f).testTag("map_size_slider")
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val nationLabel = if (config.preferredNationRuleName.isBlank()) {
                "Nation: Random"
            } else if (config.preferredLeaderName.isNotBlank()) {
                "Nation: ${config.preferredNationDisplay} (${config.preferredLeaderName})"
            } else {
                "Nation: ${config.preferredNationDisplay}"
            }
            MarbleOutlineButton(
                text = nationLabel,
                onClick = onOpenNationPicker,
                icon = Icons.Default.Flag,
                enabled = !isBusy,
                modifier = Modifier.weight(1f).testTag("solo_pick_nation_button")
            )
            MarbleOutlineButton(
                text = "Advanced",
                onClick = onOpenAdvancedConfig,
                icon = Icons.Default.Tune,
                enabled = !isBusy,
                modifier = Modifier.testTag("solo_advanced_config_button")
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "${config.topology.label} • ${config.wrap.label} • ${config.generator.label} • Barbarians: ${config.barbarians.label}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(10.dp))
        ImperialCrimsonButton(
            text = if (isBusy) "Starting server..." else "Start Single Player",
            onClick = { onLaunchSolo(config, null) },
            icon = Icons.Default.PlayArrow,
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().testTag("launch_solo_button")
        )

        if (localSaves.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            ClassicalDivider()
            Spacer(Modifier.height(10.dp))
            Text("SAVED GAMES", style = MaterialTheme.typography.labelLarge, color = classicalAccentColor())
            Spacer(Modifier.height(6.dp))
            localSaves.take(4).forEach { save ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable(enabled = !isBusy) { onLaunchSolo(config, save) }
                        .testTag("load_save_${save.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(save.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${save.nationName}  •  Turn ${save.turn} (${formatYear(save.year)})  •  ${save.ruleset}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(Icons.Default.Save, contentDescription = "Load save", tint = classicalAccentColor())
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiplayerLobbyCard(
    host: String,
    onHostChange: (String) -> Unit,
    port: String,
    onPortChange: (String) -> Unit,
    wsPath: String,
    onWsPathChange: (String) -> Unit,
    player: String,
    onPlayerChange: (String) -> Unit,
    protocol: ProtocolType,
    onProtocolChange: (ProtocolType) -> Unit,
    uiState: FreecivUiState,
    onConnectRemote: (String, Int, String, ProtocolType, String, Boolean) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onRefreshMetaserver: () -> Unit
) {
    MarbleTabletCard(modifier = Modifier.fillMaxWidth(), goldBorder = true) {
        Text("MULTIPLAYER & METASERVER", style = MaterialTheme.typography.titleMedium, color = classicalAccentColor())
        Text(
            "Connect to any standard Freeciv 3.2.x TCP server or Freeciv-web WebSocket server.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ProtocolType.entries.forEach { proto ->
                FilterChip(
                    selected = protocol == proto,
                    onClick = { onProtocolChange(proto) },
                    label = { Text(proto.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = TyrianCrimson,
                        selectedLabelColor = Color(0xFFFFF8EC)
                    ),
                    modifier = Modifier.testTag("protocol_chip_${proto.name}")
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = host,
                onValueChange = onHostChange,
                label = { Text("Host / IP") },
                singleLine = true,
                modifier = Modifier.weight(2f).testTag("remote_host_input")
            )
            OutlinedTextField(
                value = port,
                onValueChange = { onPortChange(it.filter(Char::isDigit)) },
                label = { Text("Port") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f).testTag("remote_port_input")
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = player,
                onValueChange = onPlayerChange,
                label = { Text("Username") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("remote_player_input")
            )
            if (protocol == ProtocolType.FREECIV_WEB_WS) {
                OutlinedTextField(
                    value = wsPath,
                    onValueChange = onWsPathChange,
                    label = { Text("WS Path") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("remote_wspath_input")
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        ImperialCrimsonButton(
            text = "Connect",
            onClick = {
                onConnectRemote(
                    host,
                    port.toIntOrNull() ?: if (protocol == ProtocolType.FREECIV_WEB_WS) 443 else 5556,
                    player,
                    protocol,
                    wsPath,
                    true
                )
            },
            icon = Icons.Default.Language,
            enabled = host.isNotBlank(),
            modifier = Modifier.fillMaxWidth().testTag("connect_remote_button")
        )

        if (uiState.bookmarks.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            ClassicalDivider()
            Spacer(Modifier.height(8.dp))
            Text("SAVED SERVERS", style = MaterialTheme.typography.labelLarge, color = classicalAccentColor())
            Spacer(Modifier.height(4.dp))
            uiState.bookmarks.take(4).forEach { bm ->
                val proto = runCatching { ProtocolType.valueOf(bm.protocol) }.getOrDefault(ProtocolType.STANDARD_TCP_3_2)
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable {
                            onConnectRemote(bm.host, bm.port, bm.playerName, proto, bm.wsPath, false)
                        }
                        .testTag("bookmark_item_${bm.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Bookmark, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(bm.label, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${proto.label}  •  as ${bm.playerName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteBookmark(bm.id) },
                            modifier = Modifier.testTag("delete_bookmark_${bm.id}")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete bookmark", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        ClassicalDivider()
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("LIVE META.FREECIV.ORG", style = MaterialTheme.typography.labelLarge, color = classicalAccentColor())
            IconButton(
                onClick = onRefreshMetaserver,
                modifier = Modifier.testTag("refresh_metaserver_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh metaserver list")
            }
        }

        if (uiState.isLoadingMetaserver) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = classicalAccentColor())
                Spacer(Modifier.width(8.dp))
                Text("Querying public servers...", style = MaterialTheme.typography.bodySmall)
            }
        } else if (uiState.metaserverError != null) {
            Text(
                uiState.metaserverError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        } else if (uiState.metaservers.isEmpty()) {
            Text(
                "Tap refresh to fetch active public Freeciv servers.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            uiState.metaservers.take(8).forEachIndexed { index, entry ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clip(MaterialTheme.shapes.small)
                        .clickable {
                            onHostChange(entry.host)
                            onPortChange(entry.port.toString())
                            onProtocolChange(entry.protocol)
                        }
                        .testTag("metaserver_row_$index")
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${entry.host}:${entry.port}",
                                style = MaterialTheme.typography.titleSmall,
                                color = classicalAccentColor(),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${entry.version} • ${entry.state}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (entry.message.isNotBlank() || entry.players.isNotBlank()) {
                            Text(
                                "Players: ${entry.players.ifBlank { "?" }}  ${entry.message}",
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

fun formatYear(year: Int): String = when {
    year < 0 -> "${-year} BC"
    year == 0 -> "1 AD"
    else -> "$year AD"
}
