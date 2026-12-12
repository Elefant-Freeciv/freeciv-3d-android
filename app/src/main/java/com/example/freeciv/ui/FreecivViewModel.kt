package com.example.freeciv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.freeciv.data.CatalogNationInfo
import com.example.freeciv.data.FreecivDatabase
import com.example.freeciv.data.FreecivRepository
import com.example.freeciv.data.LocalSaveEntity
import com.example.freeciv.data.NationCatalogLoader
import com.example.freeciv.data.ServerBookmarkEntity
import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.ClientUnit
import com.example.freeciv.model.ConnectionPhase
import com.example.freeciv.model.DiplomacyPact
import com.example.freeciv.model.MapTopology
import com.example.freeciv.model.MetaserverEntry
import com.example.freeciv.model.ProtocolType
import com.example.freeciv.model.UnitOrderType
import com.example.freeciv.net.FreecivActionIds
import com.example.freeciv.net.FreecivActivityCodes
import com.example.freeciv.net.FreecivSsaAgents
import com.example.freeciv.net.FreecivTransport
import com.example.freeciv.net.FreecivWebWsClient
import com.example.freeciv.net.MetaserverClient
import com.example.freeciv.net.NativeServerBridge
import com.example.freeciv.net.StandardTcpClient
import com.example.voxel.CameraCommand
import com.example.voxel.FreecivGLRenderer
import com.example.voxel.MatchStyle
import com.example.voxel.NeighborSet
import com.example.voxel.RenderTileSpec
import com.example.voxel.RenderUnitSpec
import com.example.voxel.SceneRenderMode
import com.example.voxel.TileVisibility
import com.example.voxel.VoxelExtraId
import com.example.voxel.VoxelSceneSnapshot
import com.example.voxel.VoxelTileId
import com.example.voxel.VoxelUnitId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import kotlin.math.max

enum class AppRoute {
    LOBBY,
    WORLD_MAP,
    ASSET_VIEWER
}

enum class UnitTargetMode(val label: String, val prompt: String) {
    NONE("", ""),
    MOVE("Move", "Tap destination tile to move"),
    ATTACK("Attack", "Tap enemy tile to attack"),
    BOMBARD("Bombard", "Tap target tile to bombard"),
    PARADROP("Paradrop", "Tap target tile to paradrop"),
    NUKE("Nuke", "Tap target tile for nuclear strike"),
    DIPLOMAT_ACTION("Spy / Diplomat", "Tap target city or unit tile")
}

data class UnitSelectionOutcome(
    val selectedUnitId: Int?,
    val selectedTile: Pair<Int, Int>?,
    val clearTargetMode: Boolean,
    val focusTile: Pair<Int, Int>?
)

/**
 * Pure state-transition helper for autoselecting the next unit with remaining movement points
 * when a unit exhausts its moves, receives a busy order, disappears, or a new turn begins.
 */
object UnitSelectionHelper {
    fun resolveSelection(
        prevGame: ClientGameState,
        nextGame: ClientGameState,
        prevSelectedUnitId: Int?,
        prevSelectedTile: Pair<Int, Int>?
    ): UnitSelectionOutcome {
        val myId = nextGame.myPlayerId
        if (myId < 0) {
            return UnitSelectionOutcome(null, prevSelectedTile, clearTargetMode = true, focusTile = null)
        }

        // Fortified, sentried, automated, or otherwise busy units count as having 0 movement points
        // for auto-selection and Next Unit cycling.
        val candidatePool = nextGame.units.values
            .filter { it.ownerId == myId && it.isSelectableForAutoAdvance }
            .sortedBy { it.id }

        val prevUnit = prevSelectedUnitId?.let { prevGame.units[it] }
        val nowUnit = prevSelectedUnitId?.let { nextGame.units[it] }

        val turnChanged = nextGame.turn != prevGame.turn
        val enteredRunning = prevGame.connectionPhase != ConnectionPhase.RUNNING &&
            nextGame.connectionPhase == ConnectionPhase.RUNNING
        val justExhaustedMoves = nowUnit != null &&
            prevUnit != null &&
            nowUnit.ownerId == myId &&
            prevUnit.movesLeft > 0 &&
            nowUnit.movesLeft <= 0
        val justBecameBusy = nowUnit != null &&
            prevUnit != null &&
            nowUnit.ownerId == myId &&
            prevUnit.order == UnitOrderType.IDLE &&
            nowUnit.order != UnitOrderType.IDLE
        val justDisappeared = prevSelectedUnitId != null &&
            nowUnit == null &&
            (prevUnit == null || prevUnit.ownerId == myId)

        val shouldAdvance = prevSelectedUnitId == null ||
            turnChanged ||
            enteredRunning ||
            justExhaustedMoves ||
            justBecameBusy ||
            justDisappeared

        if (shouldAdvance) {
            val next = candidatePool.firstOrNull { it.id > (prevSelectedUnitId ?: -1) }
                ?: candidatePool.firstOrNull()
            if (next != null) {
                val tile = next.x to next.y
                return UnitSelectionOutcome(
                    selectedUnitId = next.id,
                    selectedTile = tile,
                    clearTargetMode = true,
                    focusTile = if (next.id != prevSelectedUnitId || turnChanged || enteredRunning) tile else null
                )
            }
            // Keep viewing the unit that just exhausted its moves or was just ordered busy,
            // but on a fresh turn or entry never auto-select a fortified/sentried/automated unit.
            if (nowUnit != null && !turnChanged && !enteredRunning) {
                val tile = nowUnit.x to nowUnit.y
                val moved = prevUnit != null && (prevUnit.x != nowUnit.x || prevUnit.y != nowUnit.y)
                return UnitSelectionOutcome(
                    selectedUnitId = nowUnit.id,
                    selectedTile = tile,
                    clearTargetMode = true,
                    focusTile = if (moved) tile else null
                )
            }
            return UnitSelectionOutcome(
                selectedUnitId = null,
                selectedTile = prevSelectedTile,
                clearTargetMode = true,
                focusTile = null
            )
        }

        if (nowUnit != null) {
            val moved = prevUnit != null && (prevUnit.x != nowUnit.x || prevUnit.y != nowUnit.y)
            return UnitSelectionOutcome(
                selectedUnitId = nowUnit.id,
                selectedTile = if (moved) nowUnit.x to nowUnit.y else (prevSelectedTile ?: (nowUnit.x to nowUnit.y)),
                clearTargetMode = false,
                focusTile = if (moved) nowUnit.x to nowUnit.y else null
            )
        }

        return UnitSelectionOutcome(
            selectedUnitId = prevSelectedUnitId,
            selectedTile = prevSelectedTile,
            clearTargetMode = false,
            focusTile = null
        )
    }
}

data class AssetViewerUiState(
    val renderMode: SceneRenderMode = SceneRenderMode.CODEX_SINGLE,
    val activeTileIndex: Int = 15, // Medieval Town showcase by default
    val matchStyle: MatchStyle = MatchStyle.FULL,
    val blendRadius: Int = 3,
    val blendNeighbors: Boolean = true,
    val singleNeighbors: NeighborSet = NeighborSet(
        n = VoxelTileId.MEADOW, s = VoxelTileId.OCEAN, w = VoxelTileId.FOREST, e = VoxelTileId.OCEAN
    ),
    val activeExtras: Set<VoxelExtraId> = emptySet(),
    val activeUnits: List<VoxelUnitId> = listOf(VoxelUnitId.LEGION),
    val soloUnitMode: Boolean = false,
    val randomMapSeed: Int = 4242,
    val autoRotate: Boolean = false,
    val animateScene: Boolean = true,
    val meshCount: Int = 0,
    val triCount: Int = 0
)

data class FreecivUiState(
    val route: AppRoute = AppRoute.LOBBY,
    val game: ClientGameState = ClientGameState(),
    val selectedTile: Pair<Int, Int>? = null,
    val selectedUnitId: Int? = null,
    val openCityId: Int? = null,
    val targetMode: UnitTargetMode = UnitTargetMode.NONE,
    val pendingSpyTile: Pair<Int, Int>? = null,
    val showTechSheet: Boolean = false,
    val showDiplomacySheet: Boolean = false,
    val showConsoleSheet: Boolean = false,
    val showRatesDialog: Boolean = false,
    val showGameMenu: Boolean = false,
    val matchStyle: MatchStyle = MatchStyle.FULL,
    val blendNeighbors: Boolean = true,
    val metaservers: List<MetaserverEntry> = emptyList(),
    val isLoadingMetaserver: Boolean = false,
    val metaserverError: String? = null,
    val bookmarks: List<ServerBookmarkEntity> = emptyList(),
    val localSaves: List<LocalSaveEntity> = emptyList(),
    val catalogNations: List<CatalogNationInfo> = emptyList(),
    val serverLogs: List<String> = emptyList(),
    val isEmbeddedServerRunning: Boolean = false,
    val assetViewer: AssetViewerUiState = AssetViewerUiState(),
    val toastMessage: String? = null,
    val cameraCommand: CameraCommand? = null
) {
    val isMoveArmed: Boolean get() = targetMode == UnitTargetMode.MOVE
}

class FreecivViewModel(application: Application) : AndroidViewModel(application) {
    private val db = FreecivDatabase.getInstance(application)
    private val repository = FreecivRepository(db.serverBookmarkDao(), db.localSaveDao())
    private val metaserverClient = MetaserverClient()

    private val tcpClient = StandardTcpClient()
    private val wsClient = FreecivWebWsClient()
    private var activeTransport: FreecivTransport = tcpClient
    private var transportObserverJob: Job? = null
    private var soloLaunchJob: Job? = null
    private val sessionMutex = Mutex()
    private var activeSoloRuleset: String = "civ2civ3"

    private val _uiState = MutableStateFlow(FreecivUiState())
    val uiState: StateFlow<FreecivUiState> = _uiState.asStateFlow()

    val sceneSnapshot: StateFlow<VoxelSceneSnapshot> = _uiState
        .combine(NativeServerBridge.isRunning) { ui, _ ->
            buildSceneSnapshot(ui)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, VoxelSceneSnapshot())

    init {
        observeTransport(tcpClient)

        viewModelScope.launch(Dispatchers.IO) {
            val catalog = NationCatalogLoader.loadFromAssets(getApplication())
            _uiState.update { it.copy(catalogNations = catalog) }
        }
        viewModelScope.launch {
            repository.bookmarks.collect { list ->
                _uiState.update { it.copy(bookmarks = list) }
            }
        }
        viewModelScope.launch {
            repository.localSaves.collect { list ->
                _uiState.update { it.copy(localSaves = list) }
            }
        }
        viewModelScope.launch {
            NativeServerBridge.consoleLines.collect { lines ->
                _uiState.update { it.copy(serverLogs = lines) }
            }
        }
        viewModelScope.launch {
            NativeServerBridge.isRunning.collect { running ->
                _uiState.update { it.copy(isEmbeddedServerRunning = running) }
            }
        }
    }

    private fun observeTransport(transport: FreecivTransport) {
        activeTransport = transport
        transportObserverJob?.cancel()
        transportObserverJob = viewModelScope.launch {
            transport.state.collect { gameState ->
                _uiState.update { cur ->
                    val autoRoute = if (
                        cur.route == AppRoute.LOBBY &&
                        gameState.connectionPhase == ConnectionPhase.RUNNING &&
                        gameState.mapWidth > 0
                    ) AppRoute.WORLD_MAP else cur.route

                    val sel = UnitSelectionHelper.resolveSelection(
                        prevGame = cur.game,
                        nextGame = gameState,
                        prevSelectedUnitId = cur.selectedUnitId,
                        prevSelectedTile = cur.selectedTile
                    )

                    val cam = if (sel.focusTile != null && autoRoute == AppRoute.WORLD_MAP && gameState.mapWidth > 0) {
                        CameraCommand(
                            focusTile = sel.focusTile,
                            mapW = gameState.mapWidth,
                            mapH = gameState.mapHeight,
                            topologyId = gameState.topologyId,
                            mode = SceneRenderMode.WORLD_MAP
                        )
                    } else if (cur.route == AppRoute.LOBBY && autoRoute == AppRoute.WORLD_MAP) {
                        CameraCommand(
                            reset = true,
                            mapW = max(6, gameState.mapWidth),
                            mapH = max(6, gameState.mapHeight),
                            topologyId = gameState.topologyId,
                            mode = SceneRenderMode.WORLD_MAP
                        )
                    } else cur.cameraCommand

                    cur.copy(
                        route = autoRoute,
                        game = gameState,
                        selectedUnitId = sel.selectedUnitId,
                        selectedTile = sel.selectedTile,
                        targetMode = if (sel.clearTargetMode) UnitTargetMode.NONE else cur.targetMode,
                        cameraCommand = cam
                    )
                }
            }
        }
    }

    fun navigateTo(route: AppRoute) {
        _uiState.update {
            it.copy(
                route = route,
                cameraCommand = CameraCommand(
                    reset = true,
                    mode = if (route == AppRoute.WORLD_MAP) SceneRenderMode.WORLD_MAP else it.assetViewer.renderMode,
                    mapW = max(6, it.game.mapWidth),
                    mapH = max(6, it.game.mapHeight),
                    topologyId = if (route == AppRoute.WORLD_MAP) it.game.topologyId else 0
                )
            )
        }
    }

    fun refreshMetaserver() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMetaserver = true, metaserverError = null) }
            val result = metaserverClient.fetchPublicServers()
            result.fold(
                onSuccess = { list ->
                    _uiState.update { it.copy(metaservers = list, isLoadingMetaserver = false) }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingMetaserver = false,
                            metaserverError = err.message ?: "Unable to reach meta.freeciv.org"
                        )
                    }
                }
            )
        }
    }

    fun launchEmbeddedSoloGame(config: SoloLaunchConfig, loadSave: LocalSaveEntity? = null) {
        soloLaunchJob?.cancel()
        soloLaunchJob = viewModelScope.launch(Dispatchers.IO) {
            sessionMutex.withLock {
                activeTransport.disconnect()
                _uiState.update {
                    it.copy(
                        game = it.game.copy(
                            connectionPhase = ConnectionPhase.STARTING_LOCAL_SERVER,
                            statusBanner = "Starting local Freeciv 3.2.7 server..."
                        )
                    )
                }
                val ctx = getApplication<Application>()
                val dataDir = NativeServerBridge.prepareServerDataDir(ctx)
                val savesDir = File(ctx.filesDir, "freeciv_saves")
                val saveFile = loadSave?.let { File(savesDir, it.fileName) }?.takeIf { it.exists() }
                val port = 5556
                activeSoloRuleset = loadSave?.ruleset ?: config.ruleset

                val initScriptFile = if (saveFile == null) {
                    File(savesDir, "solo_init.serv").apply {
                        writeText(SoloServerSettingsHelper.buildInitScript(config))
                    }
                } else null

                val started = NativeServerBridge.startEmbeddedServer(
                    dataDir = dataDir,
                    savesDir = savesDir,
                    port = port,
                    ruleset = activeSoloRuleset,
                    saveFileToLoad = saveFile,
                    initScriptFile = initScriptFile
                )
                if (!started) {
                    _uiState.update {
                        it.copy(
                            game = it.game.copy(
                                connectionPhase = ConnectionPhase.ERROR,
                                statusBanner = "Failed to start local Freeciv 3.2.7 server"
                            )
                        )
                    }
                    return@withLock
                }

                observeTransport(tcpClient)
                val cleanPlayer = config.playerName.trim().ifBlank { "Player" }

                var joinedLobby = false
                for (attempt in 1..20) {
                    if (!NativeServerBridge.isRunning.value) break
                    val phase = tcpClient.state.value.connectionPhase
                    if (phase == ConnectionPhase.PREGAME_LOBBY || phase == ConnectionPhase.RUNNING) {
                        joinedLobby = true
                        break
                    }
                    if (attempt == 1 || phase == ConnectionPhase.ERROR || phase == ConnectionPhase.DISCONNECTED) {
                        tcpClient.connect("127.0.0.1", port, cleanPlayer)
                    }
                    for (waitTick in 1..10) {
                        val p = tcpClient.state.value.connectionPhase
                        if (p == ConnectionPhase.PREGAME_LOBBY || p == ConnectionPhase.RUNNING) {
                            joinedLobby = true
                            break
                        }
                        if (p == ConnectionPhase.ERROR) break
                        delay(100)
                    }
                    if (joinedLobby) break
                    delay(200)
                }

                if (!joinedLobby) {
                    if (!NativeServerBridge.isRunning.value) {
                        _uiState.update {
                            it.copy(
                                game = it.game.copy(
                                    connectionPhase = ConnectionPhase.ERROR,
                                    statusBanner = "Local server exited before accepting connection"
                                )
                            )
                        }
                    }
                    return@withLock
                }

                val wantsCustomNation = saveFile == null && config.preferredNationRuleName.isNotBlank()
                // Wait briefly for server CONN_INFO, PLAYER_INFO & RULESET_NATION packets to populate lobby
                for (tick in 1..35) {
                    val st = tcpClient.state.value
                    if (st.connectionPhase == ConnectionPhase.RUNNING) return@withLock
                    val hasPlayerAndNations = st.myPlayerId >= 0 &&
                        st.players.isNotEmpty() &&
                        (!wantsCustomNation || st.rulesetNations.isNotEmpty())
                    if (hasPlayerAndNations) break
                    delay(100)
                }

                if (wantsCustomNation) {
                    val lobbyState = tcpClient.state.value
                    val matchedNation = lobbyState.rulesetNations.values.firstOrNull {
                        it.ruleName.equals(config.preferredNationRuleName, ignoreCase = true) ||
                            it.adjective.equals(config.preferredNationDisplay, ignoreCase = true) ||
                            it.adjective.equals(config.preferredNationRuleName, ignoreCase = true)
                    }
                    if (matchedNation != null && lobbyState.myPlayerId >= 0) {
                        val matchedStyleId = if (config.preferredStyleName.isNotBlank()) {
                            lobbyState.rulesetStyles.values.firstOrNull {
                                it.name.equals(config.preferredStyleName, ignoreCase = true) ||
                                    it.ruleName.equals(config.preferredStyleName, ignoreCase = true)
                            }?.id ?: matchedNation.styleId
                        } else {
                            matchedNation.styleId
                        }
                        val leaderName = config.preferredLeaderName.trim()
                            .ifBlank { matchedNation.leaders.firstOrNull()?.name ?: cleanPlayer }
                        tcpClient.selectNation(
                            playerNo = lobbyState.myPlayerId,
                            nationId = matchedNation.id,
                            leaderName = leaderName,
                            isMale = config.preferredLeaderIsMale,
                            styleId = matchedStyleId
                        )
                        delay(200)
                    }
                }

                if (saveFile != null || !config.pauseInLobby) {
                    NativeServerBridge.sendCommand("/start")
                }
            }
        }
    }

    fun connectToRemoteServer(
        host: String,
        port: Int,
        playerName: String,
        protocol: ProtocolType,
        wsPath: String = "/civsocket",
        saveBookmark: Boolean = true
    ) {
        soloLaunchJob?.cancel()
        soloLaunchJob = viewModelScope.launch(Dispatchers.IO) {
            sessionMutex.withLock {
                val cleanName = playerName.trim().ifBlank { "Player" }
                if (saveBookmark && host.isNotBlank()) {
                    repository.saveBookmark(
                        ServerBookmarkEntity(
                            label = "$host:$port",
                            host = host.trim(),
                            port = port,
                            wsPath = wsPath.trim(),
                            protocol = protocol.name,
                            playerName = cleanName
                        )
                    )
                }
                if (NativeServerBridge.isRunning.value) {
                    activeTransport.disconnect()
                    NativeServerBridge.stopEmbeddedServer()
                }
                val transport = when (protocol) {
                    ProtocolType.STANDARD_TCP_3_2 -> tcpClient
                    ProtocolType.FREECIV_WEB_WS -> wsClient
                }
                observeTransport(transport)
                transport.connect(host.trim(), port, cleanName, wsPath)
            }
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { repository.deleteBookmark(id) }
    }

    fun disconnectSession() {
        soloLaunchJob?.cancel()
        _uiState.update {
            it.copy(
                route = AppRoute.LOBBY,
                selectedTile = null,
                selectedUnitId = null,
                openCityId = null,
                targetMode = UnitTargetMode.NONE,
                pendingSpyTile = null,
                showGameMenu = false
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            sessionMutex.withLock {
                activeTransport.disconnect()
                if (NativeServerBridge.isRunning.value) {
                    NativeServerBridge.stopEmbeddedServer()
                }
            }
        }
    }

    fun saveCurrentEmbeddedGame(titleInput: String) {
        val st = _uiState.value.game
        if (!NativeServerBridge.isRunning.value) {
            showToast("Saved games are managed on the remote server")
            return
        }
        val cleanName = "freeciv_${System.currentTimeMillis()}"
        NativeServerBridge.sendCommand("/save $cleanName")
        viewModelScope.launch {
            repository.recordSave(
                LocalSaveEntity(
                    title = titleInput.ifBlank { "${st.myPlayer?.nationName ?: "Freeciv"} Turn ${st.turn}" },
                    fileName = "$cleanName.sav.zst",
                    ruleset = activeSoloRuleset,
                    turn = st.turn,
                    year = st.year,
                    nationName = st.myPlayer?.nationName ?: "Nation"
                )
            )
            showToast("Game saved at Turn ${st.turn}")
        }
    }

    // --- Map & HUD Interactions ---

    fun onTileTapped(tx: Int, ty: Int) {
        val st = _uiState.value
        if (st.route != AppRoute.WORLD_MAP) return
        val g = st.game
        val w = max(1, g.mapWidth)
        val h = max(1, g.mapHeight)
        val wrapped = MapTopology.wrapNative(tx, ty, w, h, g.wrapId) ?: return
        val wx = wrapped.first
        val wy = wrapped.second
        val idx = wy * w + wx
        if (idx !in g.tiles.indices) return

        val selUnit = st.selectedUnitId?.let { g.units[it] }
        if (st.targetMode != UnitTargetMode.NONE && selUnit != null && selUnit.ownerId == g.myPlayerId) {
            when (st.targetMode) {
                UnitTargetMode.MOVE -> {
                    if (selUnit.x != wx || selUnit.y != wy) {
                        val step = MapTopology.nearestStep(selUnit.x, selUnit.y, wx, wy, w, h, g.topologyId, g.wrapId)
                        activeTransport.moveUnitStep(selUnit.id, wx, wy)
                        _uiState.update {
                            it.copy(
                                targetMode = UnitTargetMode.NONE,
                                selectedTile = (step?.nextX ?: wx) to (step?.nextY ?: wy)
                            )
                        }
                        showToast("${selUnit.typeName} moving toward ($wx, $wy)")
                        return
                    }
                }
                UnitTargetMode.ATTACK -> {
                    if (selUnit.x != wx || selUnit.y != wy) {
                        activeTransport.unitDoAction(selUnit.id, FreecivActionIds.ATTACK, wx, wy)
                        _uiState.update { it.copy(targetMode = UnitTargetMode.NONE, selectedTile = wx to wy) }
                        showToast("${selUnit.typeName} attacking ($wx, $wy)")
                        return
                    }
                }
                UnitTargetMode.BOMBARD -> {
                    activeTransport.unitDoAction(selUnit.id, FreecivActionIds.BOMBARD, wx, wy)
                    _uiState.update { it.copy(targetMode = UnitTargetMode.NONE, selectedTile = wx to wy) }
                    showToast("${selUnit.typeName} bombarding ($wx, $wy)")
                    return
                }
                UnitTargetMode.PARADROP -> {
                    activeTransport.unitDoAction(selUnit.id, FreecivActionIds.PARADROP, wx, wy)
                    _uiState.update { it.copy(targetMode = UnitTargetMode.NONE, selectedTile = wx to wy) }
                    showToast("${selUnit.typeName} paradropping to ($wx, $wy)")
                    return
                }
                UnitTargetMode.NUKE -> {
                    activeTransport.unitDoAction(selUnit.id, FreecivActionIds.NUKE, wx, wy)
                    _uiState.update { it.copy(targetMode = UnitTargetMode.NONE, selectedTile = wx to wy) }
                    showToast("Nuclear strike launched at ($wx, $wy)")
                    return
                }
                UnitTargetMode.DIPLOMAT_ACTION -> {
                    _uiState.update {
                        it.copy(
                            targetMode = UnitTargetMode.NONE,
                            selectedTile = wx to wy,
                            pendingSpyTile = wx to wy
                        )
                    }
                    return
                }
                UnitTargetMode.NONE -> Unit
            }
        }

        val tile = g.tiles[idx]
        val cityOnTile = tile.cityId?.let { g.cities[it] } ?: g.cities.values.firstOrNull { it.x == wx && it.y == wy }
        val unitsOnTile = g.units.values
            .filter { it.x == wx && it.y == wy }
            .sortedWith(
                compareByDescending<ClientUnit> { it.ownerId == g.myPlayerId }
                    .thenByDescending { it.isSelectableForAutoAdvance }
                    .thenBy { it.id }
            )
        val myUnitsOnTile = unitsOnTile.filter { it.ownerId == g.myPlayerId }
        val chosenUnit = if (st.selectedTile == (wx to wy) && unitsOnTile.size > 1) {
            val curIdx = unitsOnTile.indexOfFirst { it.id == st.selectedUnitId }
            if (curIdx >= 0) unitsOnTile[(curIdx + 1) % unitsOnTile.size] else unitsOnTile.firstOrNull()
        } else {
            myUnitsOnTile.firstOrNull { it.isSelectableForAutoAdvance }
                ?: myUnitsOnTile.firstOrNull()
                ?: unitsOnTile.firstOrNull()
        }

        val shouldOpenCity = cityOnTile != null &&
            cityOnTile.ownerId == g.myPlayerId &&
            (chosenUnit == null || (st.selectedTile == (wx to wy) && unitsOnTile.size <= 1))

        _uiState.update {
            it.copy(
                selectedTile = wx to wy,
                selectedUnitId = chosenUnit?.id ?: it.selectedUnitId,
                openCityId = if (shouldOpenCity) cityOnTile.id else null,
                targetMode = UnitTargetMode.NONE
            )
        }
    }

    fun cycleUnitOnSelectedTile() {
        val st = _uiState.value
        val coord = st.selectedTile ?: return
        val unitsOnTile = st.game.units.values
            .filter { it.x == coord.first && it.y == coord.second }
            .sortedWith(
                compareByDescending<ClientUnit> { it.ownerId == st.game.myPlayerId }
                    .thenByDescending { it.isSelectableForAutoAdvance }
                    .thenBy { it.id }
            )
        if (unitsOnTile.isEmpty()) return
        val curIdx = unitsOnTile.indexOfFirst { it.id == st.selectedUnitId }
        val next = if (curIdx >= 0) unitsOnTile[(curIdx + 1) % unitsOnTile.size] else unitsOnTile.first()
        _uiState.update {
            it.copy(selectedUnitId = next.id, targetMode = UnitTargetMode.NONE)
        }
    }

    fun selectNextIdleUnit() {
        val g = _uiState.value.game
        val pool = g.units.values
            .filter { it.ownerId == g.myPlayerId && it.isSelectableForAutoAdvance }
            .sortedBy { it.id }
        if (pool.isEmpty()) {
            showToast("No ready units with movement points left")
            return
        }
        val curId = _uiState.value.selectedUnitId
        val next = pool.firstOrNull { it.id > (curId ?: -1) } ?: pool.first()
        _uiState.update {
            it.copy(
                selectedUnitId = next.id,
                selectedTile = next.x to next.y,
                targetMode = UnitTargetMode.NONE,
                cameraCommand = CameraCommand(
                    focusTile = next.x to next.y,
                    mapW = g.mapWidth,
                    mapH = g.mapHeight,
                    topologyId = g.topologyId,
                    mode = SceneRenderMode.WORLD_MAP
                )
            )
        }
    }

    fun focusOnCoord(x: Int, y: Int) {
        val g = _uiState.value.game
        _uiState.update {
            it.copy(
                selectedTile = x to y,
                cameraCommand = CameraCommand(
                    focusTile = x to y,
                    mapW = g.mapWidth,
                    mapH = g.mapHeight,
                    topologyId = g.topologyId,
                    mode = SceneRenderMode.WORLD_MAP
                )
            )
        }
    }

    fun zoomCamera(zoomIn: Boolean) {
        val st = _uiState.value
        val mode = if (st.route == AppRoute.WORLD_MAP) SceneRenderMode.WORLD_MAP else st.assetViewer.renderMode
        _uiState.update {
            it.copy(
                cameraCommand = CameraCommand(
                    zoomFactor = if (zoomIn) 1.32f else 1f / 1.32f,
                    mode = mode,
                    mapW = max(6, st.game.mapWidth),
                    mapH = max(6, st.game.mapHeight),
                    topologyId = if (mode == SceneRenderMode.WORLD_MAP) st.game.topologyId else 0
                )
            )
        }
    }

    fun resetCamera() {
        val st = _uiState.value
        val mode = if (st.route == AppRoute.WORLD_MAP) SceneRenderMode.WORLD_MAP else st.assetViewer.renderMode
        _uiState.update {
            it.copy(
                cameraCommand = CameraCommand(
                    reset = true,
                    mode = mode,
                    mapW = max(6, st.game.mapWidth),
                    mapH = max(6, st.game.mapHeight),
                    topologyId = if (mode == SceneRenderMode.WORLD_MAP) st.game.topologyId else 0
                )
            )
        }
    }

    fun toggleTargetMode(mode: UnitTargetMode) {
        _uiState.update {
            it.copy(targetMode = if (it.targetMode == mode) UnitTargetMode.NONE else mode)
        }
    }

    fun toggleMoveArmed() = toggleTargetMode(UnitTargetMode.MOVE)

    fun dismissSpyDialog() {
        _uiState.update { it.copy(pendingSpyTile = null) }
    }

    fun openSpyDialogForCurrentOrTarget() {
        val st = _uiState.value
        val u = selectedUnit() ?: return
        val g = st.game
        val tappedTile = st.selectedTile
        val hasTargetAtSelected = tappedTile != null && (
            g.cities.values.any { it.x == tappedTile.first && it.y == tappedTile.second && it.ownerId != g.myPlayerId } ||
                g.units.values.any { it.x == tappedTile.first && it.y == tappedTile.second && it.ownerId != g.myPlayerId }
            )
        if (hasTargetAtSelected) {
            _uiState.update { it.copy(pendingSpyTile = tappedTile) }
        } else {
            val nearbyCity = g.cities.values.firstOrNull {
                it.ownerId != g.myPlayerId &&
                    max(kotlin.math.abs(it.x - u.x), kotlin.math.abs(it.y - u.y)) <= 2
            }
            if (nearbyCity != null) {
                _uiState.update { it.copy(pendingSpyTile = nearbyCity.x to nearbyCity.y) }
            } else {
                toggleTargetMode(UnitTargetMode.DIPLOMAT_ACTION)
                showToast("Tap an adjacent enemy city or unit tile")
            }
        }
    }

    // --- All Freeciv Unit Actions ---

    fun orderUnitWake() {
        val u = selectedUnit() ?: return
        activeTransport.unitSetActivity(u.id, FreecivActivityCodes.IDLE)
        showToast("${u.typeName} ready")
    }

    fun orderUnitAutoExplore() {
        val u = selectedUnit() ?: return
        activeTransport.unitSetSsa(u.id, FreecivSsaAgents.AUTOEXPLORE)
        showToast("${u.typeName} auto-exploring")
    }

    fun orderUnitAutoWorker() {
        val u = selectedUnit() ?: return
        activeTransport.unitSetSsa(u.id, FreecivSsaAgents.AUTOSETTLER)
        showToast("${u.typeName} auto-working")
    }

    fun requestCityNameSuggestion(unitId: Int) {
        if (unitId > 0) {
            activeTransport.requestCityNameSuggestion(unitId)
        }
    }

    fun orderUnitFoundCity(cityName: String) {
        val u = selectedUnit() ?: return
        if (!CityFoundingHelper.canUnitFoundCity(u, _uiState.value.game)) {
            showToast("Cannot found city on this tile")
            return
        }
        val name = cityName.ifBlank { "New City" }
        activeTransport.unitFoundCity(u.id, name)
        showToast("Founding $name...")
    }

    fun orderUnitJoinCity() {
        val u = selectedUnit() ?: return
        val city = findCityAt(u.x, u.y)
        if (city == null) {
            showToast("Move unit onto a friendly city to join")
            return
        }
        activeTransport.unitDoActionOnTarget(u.id, city.id, FreecivActionIds.JOIN_CITY)
        showToast("${u.typeName} joining ${city.name}")
    }

    fun orderUnitFortify() {
        val u = selectedUnit() ?: return
        activeTransport.unitSetActivity(u.id, FreecivActivityCodes.FORTIFYING)
        showToast("${u.typeName} fortifying")
    }

    fun orderUnitSentry() {
        val u = selectedUnit() ?: return
        activeTransport.unitSetActivity(u.id, FreecivActivityCodes.SENTRY)
        showToast("${u.typeName} on sentry")
    }

    fun orderUnitHeal() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.HEAL_UNIT, u.x, u.y)
        showToast("${u.typeName} healing")
    }

    fun orderUnitHomeCity() {
        val u = selectedUnit() ?: return
        val city = findCityAt(u.x, u.y)
        if (city == null) {
            showToast("Move unit inside a friendly city to set home city")
            return
        }
        activeTransport.unitDoActionOnTarget(u.id, city.id, FreecivActionIds.HOME_CITY)
        showToast("Home city set to ${city.name}")
    }

    fun orderUnitUpgrade() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoActionOnTarget(u.id, u.id, FreecivActionIds.UPGRADE_UNIT)
        showToast("Upgrading ${u.typeName}")
    }

    fun orderUnitConvert() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoActionOnTarget(u.id, u.id, FreecivActionIds.CONVERT)
        showToast("Converting ${u.typeName}")
    }

    fun orderUnitAirlift(targetCityId: Int) {
        val u = selectedUnit() ?: return
        val destCity = _uiState.value.game.cities[targetCityId]
        activeTransport.unitDoActionOnTarget(u.id, targetCityId, FreecivActionIds.AIRLIFT)
        showToast("Airlifting ${u.typeName} to ${destCity?.name ?: "city"}")
    }

    fun orderUnitTradeRoute() {
        val u = selectedUnit() ?: return
        val city = findCityAt(u.x, u.y)
        if (city == null) {
            showToast("Move caravan/freight onto a city tile")
            return
        }
        activeTransport.unitDoActionOnTarget(u.id, city.id, FreecivActionIds.TRADE_ROUTE)
        showToast("Establishing trade route in ${city.name}")
    }

    fun orderUnitMarketplace() {
        val u = selectedUnit() ?: return
        val city = findCityAt(u.x, u.y)
        if (city == null) {
            showToast("Move caravan/freight onto a city tile")
            return
        }
        activeTransport.unitDoActionOnTarget(u.id, city.id, FreecivActionIds.MARKETPLACE)
        showToast("Entering marketplace in ${city.name}")
    }

    fun orderUnitHelpWonder() {
        val u = selectedUnit() ?: return
        val city = findCityAt(u.x, u.y)
        if (city == null) {
            showToast("Move caravan/freight onto a friendly Wonder city")
            return
        }
        activeTransport.unitDoActionOnTarget(u.id, city.id, FreecivActionIds.HELP_WONDER)
        showToast("Helping build Wonder in ${city.name}")
    }

    fun orderUnitBoard() {
        val u = selectedUnit() ?: return
        val transport = _uiState.value.game.units.values.firstOrNull {
            it.id != u.id && it.x == u.x && it.y == u.y && it.ownerId == u.ownerId
        }
        if (transport == null) {
            showToast("No friendly transport on tile")
            return
        }
        activeTransport.unitDoActionOnTarget(u.id, transport.id, FreecivActionIds.TRANSPORT_BOARD)
        showToast("Boarding ${transport.typeName}")
    }

    fun orderUnitDeboard() {
        val u = selectedUnit() ?: return
        val transport = _uiState.value.game.units.values.firstOrNull {
            it.id != u.id && it.x == u.x && it.y == u.y && it.ownerId == u.ownerId
        }
        activeTransport.unitDoActionOnTarget(u.id, transport?.id ?: u.id, FreecivActionIds.TRANSPORT_DEBOARD)
        showToast("${u.typeName} deboarding")
    }

    fun orderUnitLoadCargo() {
        val u = selectedUnit() ?: return
        val cargo = _uiState.value.game.units.values.firstOrNull {
            it.id != u.id && it.x == u.x && it.y == u.y && it.ownerId == u.ownerId
        }
        if (cargo == null) {
            showToast("No cargo unit on tile")
            return
        }
        activeTransport.unitDoActionOnTarget(u.id, cargo.id, FreecivActionIds.TRANSPORT_LOAD)
        showToast("Loading ${cargo.typeName}")
    }

    fun orderUnitUnloadCargo() {
        val u = selectedUnit() ?: return
        val cargo = _uiState.value.game.units.values.firstOrNull {
            it.id != u.id && it.x == u.x && it.y == u.y && it.ownerId == u.ownerId
        }
        if (cargo == null) {
            showToast("No cargo unit on tile")
            return
        }
        activeTransport.unitDoActionOnTarget(u.id, cargo.id, FreecivActionIds.TRANSPORT_UNLOAD)
        showToast("Unloading ${cargo.typeName}")
    }

    fun orderUnitBuildRoad() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.ROAD, u.x, u.y)
        showToast("${u.typeName} building road / rail")
    }

    fun orderUnitBuildIrrigation() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.IRRIGATE, u.x, u.y)
        showToast("${u.typeName} building irrigation")
    }

    fun orderUnitBuildMine() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.MINE, u.x, u.y)
        showToast("${u.typeName} building mine")
    }

    fun orderUnitCultivate() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.CULTIVATE, u.x, u.y)
        showToast("${u.typeName} cultivating terrain")
    }

    fun orderUnitPlant() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.PLANT, u.x, u.y)
        showToast("${u.typeName} planting forest")
    }

    fun orderUnitTransform() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.TRANSFORM_TERRAIN, u.x, u.y)
        showToast("${u.typeName} transforming terrain")
    }

    fun orderUnitBuildFortress() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.BASE, u.x, u.y, FreecivActionIds.SUB_TARGET_FORTRESS)
        showToast("${u.typeName} building fortress")
    }

    fun orderUnitBuildAirbase() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.BASE, u.x, u.y, FreecivActionIds.SUB_TARGET_AIRBASE)
        showToast("${u.typeName} building airbase")
    }

    fun orderUnitClean() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.CLEAN, u.x, u.y)
        showToast("${u.typeName} cleaning pollution / fallout")
    }

    fun orderUnitPillage() {
        val u = selectedUnit() ?: return
        activeTransport.unitDoAction(u.id, FreecivActionIds.PILLAGE, u.x, u.y)
        showToast("${u.typeName} pillaging")
    }

    fun orderUnitCaptureUnits() {
        val u = selectedUnit() ?: return
        val tgt = _uiState.value.selectedTile ?: (u.x to u.y)
        activeTransport.unitDoAction(u.id, FreecivActionIds.CAPTURE_UNITS, tgt.first, tgt.second)
        showToast("${u.typeName} capturing units")
    }

    fun orderUnitConquerCity() {
        val u = selectedUnit() ?: return
        val tgt = _uiState.value.selectedTile ?: (u.x to u.y)
        val city = findCityAt(tgt.first, tgt.second)
        if (city == null) {
            showToast("Select a tile with an enemy city")
            return
        }
        activeTransport.unitDoActionOnTarget(u.id, city.id, FreecivActionIds.CONQUER_CITY)
        showToast("${u.typeName} conquering ${city.name}")
    }

    fun orderUnitSpyAction(actionId: Int, tx: Int, ty: Int) {
        val u = selectedUnit() ?: return
        val g = _uiState.value.game
        when (actionId) {
            FreecivActionIds.ESTABLISH_EMBASSY,
            FreecivActionIds.SPY_INVESTIGATE_CITY,
            FreecivActionIds.SPY_POISON,
            FreecivActionIds.SPY_STEAL_GOLD,
            FreecivActionIds.SPY_SABOTAGE_CITY,
            FreecivActionIds.SPY_SABOTAGE_CITY_PRODUCTION,
            FreecivActionIds.SPY_STEAL_TECH,
            FreecivActionIds.SPY_INCITE_CITY -> {
                val city = findCityAt(tx, ty)
                if (city == null) {
                    showToast("No city at ($tx, $ty) for diplomatic action")
                    return
                }
                activeTransport.unitDoActionOnTarget(u.id, city.id, actionId)
                showToast("${u.typeName} mission dispatched to ${city.name}")
            }
            FreecivActionIds.SPY_BRIBE_UNIT,
            FreecivActionIds.SPY_SABOTAGE_UNIT -> {
                val targetUnit = g.units.values.firstOrNull { it.x == tx && it.y == ty && it.ownerId != g.myPlayerId }
                if (targetUnit == null) {
                    showToast("No foreign unit at ($tx, $ty)")
                    return
                }
                activeTransport.unitDoActionOnTarget(u.id, targetUnit.id, actionId)
                showToast("${u.typeName} targeting ${targetUnit.typeName}")
            }
            else -> {
                activeTransport.unitDoAction(u.id, actionId, tx, ty)
                showToast("${u.typeName} action sent to ($tx, $ty)")
            }
        }
        _uiState.update { it.copy(pendingSpyTile = null) }
    }

    fun orderUnitDisband(recover: Boolean = false) {
        val u = selectedUnit() ?: return
        activeTransport.unitDisband(u.id, recover = recover)
        showToast(if (recover) "${u.typeName} recycled" else "${u.typeName} disbanded")
    }

    fun endTurn() {
        activeTransport.sendTurnDone()
        showToast("Turn ended — awaiting server resolution")
    }

    fun openCity(cityId: Int?) {
        _uiState.update { it.copy(openCityId = cityId) }
    }

    fun cityChangeProduction(cityId: Int, isUnit: Boolean, kindId: Int) {
        activeTransport.cityChangeProduction(cityId, isUnit, kindId)
    }

    fun cityBuyProduction(cityId: Int) {
        activeTransport.cityBuyProduction(cityId)
        showToast("Rush-buy order dispatched")
    }

    fun cityToggleWorker(cityId: Int, dx: Int, dy: Int, assign: Boolean) {
        activeTransport.cityToggleWorker(cityId, dx, dy, assign)
    }

    fun setTechResearch(techId: Int) {
        activeTransport.setResearchTech(techId)
        showToast("Research target updated")
    }

    fun setTaxRates(tax: Int, science: Int, luxury: Int) {
        activeTransport.setTaxRates(tax, science, luxury)
        _uiState.update { it.copy(showRatesDialog = false) }
        showToast("Tax rates: $tax% Tax / $science% Sci / $luxury% Lux")
    }

    fun sendDiplomacy(targetPlayerId: Int, pact: DiplomacyPact) {
        activeTransport.sendDiplomacyAction(targetPlayerId, pact)
        showToast("Treaty proposal sent (${pact.name})")
    }

    fun sendConsoleOrChat(text: String) {
        if (text.isBlank()) return
        if (text.startsWith("/") && NativeServerBridge.isRunning.value) {
            NativeServerBridge.sendCommand(text)
        } else {
            activeTransport.sendChatOrCommand(text)
        }
    }

    fun setReady(ready: Boolean) {
        if (_uiState.value.game.myPlayerId < 0) {
            showToast("Waiting for player slot assignment...")
            return
        }
        activeTransport.setPlayerReady(ready)
    }

    fun selectLobbyNation(nationId: Int, leaderName: String, isMale: Boolean, styleId: Int) {
        val myId = _uiState.value.game.myPlayerId
        if (myId < 0) {
            showToast("Waiting for player slot assignment...")
            return
        }
        activeTransport.selectNation(myId, nationId, leaderName, isMale, styleId)
    }

    fun startEmbeddedGameNow() {
        if (NativeServerBridge.isRunning.value) {
            NativeServerBridge.sendCommand("/start")
            showToast("Starting game...")
        }
    }

    fun setSheetFlags(
        tech: Boolean? = null,
        diplomacy: Boolean? = null,
        console: Boolean? = null,
        rates: Boolean? = null,
        menu: Boolean? = null
    ) {
        _uiState.update {
            it.copy(
                showTechSheet = tech ?: it.showTechSheet,
                showDiplomacySheet = diplomacy ?: it.showDiplomacySheet,
                showConsoleSheet = console ?: it.showConsoleSheet,
                showRatesDialog = rates ?: it.showRatesDialog,
                showGameMenu = menu ?: it.showGameMenu
            )
        }
    }

    fun setWorldMatchStyle(style: MatchStyle) {
        _uiState.update { it.copy(matchStyle = style) }
    }

    fun toggleWorldBlendNeighbors() {
        _uiState.update { it.copy(blendNeighbors = !it.blendNeighbors) }
    }

    // --- 3D Asset Viewer Controls ---
    fun updateAssetViewer(transform: (AssetViewerUiState) -> AssetViewerUiState) {
        _uiState.update { st ->
            val nextViewer = transform(st.assetViewer)
            val modeChanged = nextViewer.renderMode != st.assetViewer.renderMode
            st.copy(
                assetViewer = nextViewer,
                cameraCommand = if (modeChanged) {
                    CameraCommand(reset = true, mode = nextViewer.renderMode, mapW = 6, mapH = 6)
                } else st.cameraCommand
            )
        }
    }

    fun onRendererStats(meshes: Int, tris: Int) {
        _uiState.update { it.copy(assetViewer = it.assetViewer.copy(meshCount = meshes, triCount = tris)) }
    }

    fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
        viewModelScope.launch {
            delay(2800)
            _uiState.update { if (it.toastMessage == msg) it.copy(toastMessage = null) else it }
        }
    }

    private fun selectedUnit(): ClientUnit? {
        val id = _uiState.value.selectedUnitId ?: return null
        return _uiState.value.game.units[id]
    }

    private fun findCityAt(x: Int, y: Int) =
        _uiState.value.game.cities.values.firstOrNull { it.x == x && it.y == y }

    private fun buildSceneSnapshot(ui: FreecivUiState): VoxelSceneSnapshot {
        if (ui.route == AppRoute.LOBBY) {
            val showcase = FreecivGLRenderer.generateShowcase6x6(ui.assetViewer.randomMapSeed)
            return VoxelSceneSnapshot(
                mode = SceneRenderMode.CODEX_RANDOM_MAP,
                mapWidth = 6,
                mapHeight = 6,
                tiles = showcase.mapIndexed { idx, tid ->
                    RenderTileSpec(idx % 6, idx / 6, tid, TileVisibility.VISIBLE)
                },
                matchStyle = MatchStyle.FULL,
                blendRadius = 3,
                blendNeighbors = true,
                autoRotate = true,
                animateScene = true
            )
        }

        if (ui.route == AppRoute.ASSET_VIEWER) {
            val c = ui.assetViewer
            val activeTile = VoxelTileId.entries.getOrElse(c.activeTileIndex) { VoxelTileId.FOREST }
            val effectiveMode = if (c.soloUnitMode && c.activeUnits.isNotEmpty() && c.renderMode == SceneRenderMode.CODEX_SINGLE) {
                SceneRenderMode.CODEX_UNIT_SOLO
            } else c.renderMode

            val randTiles = if (effectiveMode == SceneRenderMode.CODEX_RANDOM_MAP) {
                FreecivGLRenderer.generateShowcase6x6(c.randomMapSeed).mapIndexed { idx, tid ->
                    RenderTileSpec(idx % 6, idx / 6, tid, TileVisibility.VISIBLE)
                }
            } else emptyList()

            return VoxelSceneSnapshot(
                mode = effectiveMode,
                mapWidth = 6,
                mapHeight = 6,
                tiles = randTiles,
                matchStyle = c.matchStyle,
                blendRadius = c.blendRadius,
                blendNeighbors = c.blendNeighbors,
                codexSingleTile = activeTile,
                codexSingleNeighbors = c.singleNeighbors,
                codexExtras = c.activeExtras,
                codexUnits = c.activeUnits,
                autoRotate = c.autoRotate,
                animateScene = c.animateScene
            )
        }

        // WORLD_MAP mode driven strictly by live server packets
        val g = ui.game
        val renderTiles = g.tiles.map { t ->
            val ownerCol = t.ownerPlayerId?.let { g.players[it]?.colorHex }
            val city = t.cityId?.let { g.cities[it] }
                ?: g.cities.values.firstOrNull { it.x == t.x && it.y == t.y }
            val displayExtras = if (city != null) {
                t.extras.filterTo(mutableSetOf()) {
                    it != VoxelExtraId.IRRIGATION &&
                        it != VoxelExtraId.FARMLAND &&
                        it != VoxelExtraId.VILLAGE &&
                        it != VoxelExtraId.RUINS
                }
            } else {
                t.extras
            }
            val cityImprs = city?.buildings
                ?.mapNotNull { g.rulesetBuildings[it]?.name }
                ?.sorted()
                ?: emptyList()
            RenderTileSpec(
                x = t.x,
                y = t.y,
                tileId = t.visualTile,
                visibility = t.visibility,
                extras = displayExtras,
                ownerColorHex = ownerCol,
                hasCity = city != null,
                cityId = city?.id,
                cityName = city?.name,
                citySize = city?.size ?: 0,
                cityImprovements = cityImprs,
                cityOwnerColorHex = city?.ownerId?.let { g.players[it]?.colorHex }
            )
        }
        val renderUnits = g.units.values.map { u ->
            RenderUnitSpec(
                id = u.id,
                x = u.x,
                y = u.y,
                unitId = u.visualId,
                ownerColorHex = g.players[u.ownerId]?.colorHex ?: 0xC62828,
                isSelected = u.id == ui.selectedUnitId
            )
        }
        return VoxelSceneSnapshot(
            mode = SceneRenderMode.WORLD_MAP,
            mapWidth = max(1, g.mapWidth),
            mapHeight = max(1, g.mapHeight),
            topologyId = g.topologyId,
            wrapId = g.wrapId,
            tiles = renderTiles,
            units = renderUnits,
            matchStyle = ui.matchStyle,
            blendRadius = 3,
            blendNeighbors = ui.blendNeighbors,
            selectedTileX = ui.selectedTile?.first,
            selectedTileY = ui.selectedTile?.second,
            autoRotate = false,
            animateScene = true
        )
    }
}
