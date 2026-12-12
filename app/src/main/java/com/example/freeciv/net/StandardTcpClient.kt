package com.example.freeciv.net

import com.example.freeciv.model.BuildRequirement
import com.example.freeciv.model.ClientCity
import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.ClientPlayer
import com.example.freeciv.model.ClientUnit
import com.example.freeciv.model.ConnectionPhase
import com.example.freeciv.model.DiplomacyPact
import com.example.freeciv.model.FreecivBuildingGenus
import com.example.freeciv.model.FreecivReqKinds
import com.example.freeciv.model.FreecivTerrainClass
import com.example.freeciv.model.GameMessage
import com.example.freeciv.model.MapTileState
import com.example.freeciv.model.MapTopology
import com.example.freeciv.model.NationLeaderInfo
import com.example.freeciv.model.ProtocolType
import com.example.freeciv.model.RulesetBuildingInfo
import com.example.freeciv.model.RulesetNationInfo
import com.example.freeciv.model.RulesetStyleInfo
import com.example.freeciv.model.RulesetTechInfo
import com.example.freeciv.model.RulesetTerrainInfo
import com.example.freeciv.model.RulesetUnitClassInfo
import com.example.freeciv.model.RulesetUnitInfo
import com.example.freeciv.model.UnitOrderType
import com.example.voxel.TileVisibility
import com.example.voxel.VoxelExtraId
import com.example.voxel.VoxelTileId
import com.example.voxel.VoxelUnitId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * Standard Freeciv 3.2.x binary TCP client backed by the upstream Freeciv 3.2.7
 * C networking/packet layer (libfreeciv_client_net.so via JNI).
 * Connects identically to the local embedded Android freeciv-server (127.0.0.1:5556)
 * and external standard Freeciv 3.2.x multiplayer servers.
 */
class StandardTcpClient : FreecivTransport {
    override val protocol: ProtocolType = ProtocolType.STANDARD_TCP_3_2

    private val _state = MutableStateFlow(ClientGameState(activeProtocol = ProtocolType.STANDARD_TCP_3_2))
    override val state: StateFlow<ClientGameState> = _state.asStateFlow()

    private var msgSeq = 1L
    private val pendingKnownTechs = mutableMapOf<Int, Set<Int>>()
    private val pendingResearch = mutableMapOf<Int, Triple<Int, Int, Int>>()
    private val pendingDiplstate = mutableMapOf<Int, MutableMap<Int, DiplomacyPact>>()
    private val pendingNukeUnitIds = mutableSetOf<Int>()
    private val pendingCitiesUnitIds = mutableSetOf<Int>()
    private val pendingSpaceBuildingIds = mutableSetOf<Int>()
    private val pendingNationPickable = mutableMapOf<Int, Boolean>()

    @Volatile
    private var nativeLoaded = false

    private fun ensureLoaded(): Boolean {
        if (nativeLoaded) return true
        return try {
            System.loadLibrary("freeciv_client_net")
            nativeLoaded = true
            true
        } catch (t: Throwable) {
            _state.update {
                it.copy(
                    connectionPhase = ConnectionPhase.ERROR,
                    statusBanner = "Native client codec unavailable: ${t.message}"
                )
            }
            false
        }
    }

    override suspend fun connect(host: String, port: Int, playerName: String, wsPath: String) {
        disconnect()
        if (!ensureLoaded()) return

        _state.update {
            it.copy(
                connectionPhase = ConnectionPhase.CONNECTING,
                activeProtocol = ProtocolType.STANDARD_TCP_3_2,
                connectedHost = host,
                connectedPort = port,
                statusBanner = "Connecting via Freeciv 3.2.x TCP to $host:$port..."
            )
        }

        val ok = withContext(Dispatchers.IO) {
            nativeConnect(host, port, playerName)
        }
        if (!ok) {
            _state.update {
                it.copy(
                    connectionPhase = ConnectionPhase.ERROR,
                    statusBanner = "Could not connect to $host:$port"
                )
            }
        }
    }

    override fun disconnect() {
        if (nativeLoaded) {
            nativeDisconnect()
        }
        pendingKnownTechs.clear()
        pendingResearch.clear()
        pendingDiplstate.clear()
        pendingNukeUnitIds.clear()
        pendingCitiesUnitIds.clear()
        pendingSpaceBuildingIds.clear()
        pendingNationPickable.clear()
        _state.value = ClientGameState(
            activeProtocol = ProtocolType.STANDARD_TCP_3_2,
            connectionPhase = ConnectionPhase.DISCONNECTED,
            statusBanner = "Disconnected",
            myPlayerId = -1
        )
    }

    override fun sendChatOrCommand(text: String) {
        if (nativeLoaded) nativeSendChat(text)
    }

    override fun setPlayerReady(ready: Boolean) {
        val pid = _state.value.myPlayerId
        if (nativeLoaded && pid >= 0) nativeSendReady(pid, ready)
    }

    override fun selectNation(playerNo: Int, nationId: Int, leaderName: String, isMale: Boolean, styleId: Int) {
        if (!nativeLoaded) return
        val targetPlayer = if (playerNo >= 0) playerNo else _state.value.myPlayerId
        if (targetPlayer >= 0) {
            nativeSendSelectNation(targetPlayer, nationId, leaderName, isMale, styleId)
        }
    }

    override fun moveUnitStep(unitId: Int, targetX: Int, targetY: Int) {
        if (!nativeLoaded) return
        val w = max(1, _state.value.mapWidth)
        nativeSendUnitMove(unitId, targetY * w + targetX)
    }

    override fun unitFoundCity(unitId: Int, cityName: String) {
        if (!nativeLoaded) return
        val u = _state.value.units[unitId] ?: return
        val w = max(1, _state.value.mapWidth)
        nativeSendUnitAction(
            unitId,
            u.y * w + u.x,
            FreecivActionIds.FOUND_CITY,
            FreecivActionIds.SUB_TARGET_NONE,
            cityName
        )
    }

    override fun requestCityNameSuggestion(unitId: Int) {
        if (nativeLoaded && unitId > 0) {
            nativeSendCityNameSuggestionReq(unitId)
        }
    }

    override fun unitDoAction(unitId: Int, actionId: Int, targetX: Int, targetY: Int, subTargetId: Int, name: String) {
        if (!nativeLoaded) return
        val w = max(1, _state.value.mapWidth)
        nativeSendUnitAction(unitId, targetY * w + targetX, actionId, subTargetId, name)
    }

    override fun unitDoActionOnTarget(unitId: Int, targetId: Int, actionId: Int, subTargetId: Int, name: String) {
        if (!nativeLoaded) return
        nativeSendUnitAction(unitId, targetId, actionId, subTargetId, name)
    }

    override fun unitSetActivity(unitId: Int, activityCode: Int, targetExtra: Int) {
        if (nativeLoaded) nativeSendUnitActivity(unitId, activityCode, targetExtra)
    }

    override fun unitSetSsa(unitId: Int, ssaCode: Int) {
        if (nativeLoaded) nativeSendUnitSsa(unitId, ssaCode)
    }

    override fun unitDisband(unitId: Int, recover: Boolean) {
        if (nativeLoaded) {
            val act = if (recover) FreecivActionIds.DISBAND_UNIT_RECOVER else FreecivActionIds.DISBAND_UNIT
            nativeSendUnitAction(unitId, unitId, act, FreecivActionIds.SUB_TARGET_NONE, "")
        }
    }

    override fun cityChangeProduction(cityId: Int, isUnit: Boolean, kindId: Int) {
        if (nativeLoaded) nativeSendCityChange(cityId, if (isUnit) 1 else 0, kindId)
    }

    override fun cityBuyProduction(cityId: Int) {
        if (nativeLoaded) nativeSendCityBuy(cityId)
    }

    override fun cityToggleWorker(cityId: Int, offsetX: Int, offsetY: Int, assign: Boolean) {
        if (!nativeLoaded) return
        val st = _state.value
        val city = st.cities[cityId] ?: return
        val w = max(1, st.mapWidth)
        val h = max(1, st.mapHeight)
        val (tx, ty) = MapTopology.wrapNativeCoerced(city.x + offsetX, city.y + offsetY, w, h, st.wrapId)
        nativeSendCityWorker(cityId, ty * w + tx, assign)
    }

    override fun cityRename(cityId: Int, newName: String) {
        if (nativeLoaded) nativeSendCityRename(cityId, newName)
    }

    override fun setResearchTech(techId: Int) {
        if (nativeLoaded) nativeSendResearch(techId)
    }

    override fun setTaxRates(tax: Int, science: Int, luxury: Int) {
        if (nativeLoaded) nativeSendRates(tax, science, luxury)
    }

    override fun sendDiplomacyAction(targetPlayerId: Int, pact: DiplomacyPact) {
        if (nativeLoaded) nativeSendDiplomacy(targetPlayerId, pact.ordinal)
    }

    override fun sendTurnDone() {
        _state.update { it.copy(turnDoneSent = true) }
        if (nativeLoaded) nativeSendTurnDone(_state.value.turn)
    }

    // --- Callbacks invoked from native Freeciv 3.2.7 packet handler (libfreeciv_client_net.so) ---

    @Suppress("unused")
    fun onJoinReply(accepted: Boolean, connId: Int, message: String) {
        _state.update {
            val nextPhase = when {
                !accepted -> ConnectionPhase.ERROR
                it.connectionPhase == ConnectionPhase.RUNNING -> ConnectionPhase.RUNNING
                else -> ConnectionPhase.PREGAME_LOBBY
            }
            it.copy(
                connectionPhase = nextPhase,
                myPlayerId = if (connId >= 0) connId else it.myPlayerId,
                statusBanner = when {
                    !accepted -> "Server refused: $message"
                    nextPhase == ConnectionPhase.RUNNING -> it.statusBanner
                    else -> "Connected to Freeciv 3.2.x server"
                }
            )
        }
    }

    @Suppress("unused")
    fun onMapInfo(xsize: Int, ysize: Int, topologyId: Int = 0, wrapId: Int = 1) {
        val w = max(1, xsize)
        val h = max(1, ysize)
        _state.update { st ->
            val preserveTiles = st.connectionPhase == ConnectionPhase.RUNNING &&
                st.mapWidth == w &&
                st.mapHeight == h &&
                st.tiles.size == w * h
            val nextTiles = if (preserveTiles) {
                st.tiles
            } else {
                List(w * h) { idx ->
                    MapTileState(
                        x = idx % w,
                        y = idx / w,
                        terrainId = 0,
                        terrainName = "Ocean",
                        visualTile = VoxelTileId.OCEAN,
                        visibility = TileVisibility.UNEXPLORED
                    )
                }
            }
            st.copy(
                mapWidth = w,
                mapHeight = h,
                topologyId = topologyId,
                wrapId = wrapId,
                tiles = nextTiles
            )
        }
    }

    @JvmOverloads
    @Suppress("unused")
    fun onGameInfo(turn: Int, year: Int, cityMinDist: Int = -1) {
        _state.update {
            it.copy(
                connectionPhase = ConnectionPhase.RUNNING,
                turn = turn,
                year = year,
                turnDoneSent = false,
                cityMinDist = if (cityMinDist > 0) cityMinDist else it.cityMinDist,
                statusBanner = "Turn $turn (${formatYear(year)})"
            )
        }
    }

    @Suppress("unused")
    fun onGameWorldInfo(wonderPairs: IntArray, globalKnownTechs: IntArray) {
        val wonders = buildMap {
            var i = 0
            while (i + 1 < wonderPairs.size) {
                put(wonderPairs[i], wonderPairs[i + 1])
                i += 2
            }
        }
        val techs = globalKnownTechs.toSet()
        _state.update {
            it.copy(
                greatWonderOwners = wonders,
                globalKnownTechIds = techs
            )
        }
    }

    @Suppress("unused")
    fun onTileInfo(
        tileIdx: Int,
        terrainId: Int,
        known: Int,
        owner: Int,
        cityId: Int,
        extraMask: Int,
        rawExtras: IntArray = intArrayOf()
    ) {
        _state.update { st ->
            val w = max(1, st.mapWidth)
            if (tileIdx !in st.tiles.indices) return@update st
            val tx = tileIdx % w
            val ty = tileIdx / w
            val rTer = st.rulesetTerrains[terrainId]
            val terName = rTer?.name ?: "Grassland"
            val vis = when (known) {
                0 -> TileVisibility.UNEXPLORED
                1 -> TileVisibility.FOGGED
                else -> TileVisibility.VISIBLE
            }
            val extras = mutableSetOf<VoxelExtraId>()
            if ((extraMask and 1) != 0) extras.add(VoxelExtraId.ROAD)
            if ((extraMask and 2) != 0) extras.add(VoxelExtraId.RAILROAD)
            if ((extraMask and 4) != 0) extras.add(VoxelExtraId.IRRIGATION)
            if ((extraMask and 8) != 0) extras.add(VoxelExtraId.MINE)
            if ((extraMask and 16) != 0) extras.add(VoxelExtraId.RIVER)
            if ((extraMask and 32) != 0) extras.add(VoxelExtraId.FORTRESS)
            if ((extraMask and 64) != 0) extras.add(VoxelExtraId.AIRBASE)
            if ((extraMask and 128) != 0) extras.add(VoxelExtraId.FARMLAND)

            val cid = if (cityId > 0) cityId else st.tiles[tileIdx].cityId
                ?: st.cities.values.firstOrNull { it.x == tx && it.y == ty }?.id
            val city = cid?.let { st.cities[it] }
            val visual = TerrainMapper.mapTerrainNameToVoxel(
                terName,
                hasCity = city != null,
                citySize = city?.size ?: 0,
                hasIrrigation = VoxelExtraId.IRRIGATION in extras,
                hasFarmland = VoxelExtraId.FARMLAND in extras
            )
            val updated = st.tiles.toMutableList()
            updated[tileIdx] = MapTileState(
                x = tx,
                y = ty,
                terrainId = terrainId,
                terrainName = terName,
                visualTile = visual,
                extras = extras,
                ownerPlayerId = if (owner in 0 until MAX_PLAYER_SLOTS) owner else null,
                cityId = cid,
                visibility = vis,
                foodYield = rTer?.food ?: 1,
                shieldYield = rTer?.shield ?: 1,
                tradeYield = rTer?.trade ?: 1,
                rawExtraIds = rawExtras.toSet()
            )
            st.copy(tiles = updated)
        }
    }

    @Suppress("unused")
    fun onRulesetTerrain(
        id: Int,
        name: String,
        food: Int,
        shield: Int,
        trade: Int,
        moveCost: Int,
        defBonus: Int,
        tclass: Int = FreecivTerrainClass.LAND,
        nativeClasses: IntArray = intArrayOf(),
        flagIds: IntArray = intArrayOf()
    ) {
        val cleanName = FreecivStrings.stripIntlQualifier(name)
        val info = RulesetTerrainInfo(
            id = id,
            name = cleanName,
            food = food,
            shield = shield,
            trade = trade,
            moveCost = moveCost,
            defenseBonus = defBonus,
            tclass = tclass,
            nativeUnitClasses = nativeClasses.toSet(),
            terrainFlagIds = flagIds.toSet()
        )
        _state.update { it.copy(rulesetTerrains = it.rulesetTerrains + (id to info)) }
    }

    @Suppress("unused")
    fun onRulesetTerrainFlag(id: Int, name: String) {
        val cleanName = FreecivStrings.stripIntlQualifier(name)
        _state.update { it.copy(rulesetTerrainFlagNames = it.rulesetTerrainFlagNames + (id to cleanName)) }
    }

    @Suppress("unused")
    fun onRulesetExtra(id: Int, ruleName: String) {
        val cleanName = FreecivStrings.stripIntlQualifier(ruleName)
        _state.update { it.copy(rulesetExtraNames = it.rulesetExtraNames + (id to cleanName)) }
    }

    @Suppress("unused")
    fun onRulesetUnitClass(id: Int, name: String, buildAnywhere: Boolean) {
        val cleanName = FreecivStrings.stripIntlQualifier(name)
        val info = RulesetUnitClassInfo(id = id, name = cleanName, buildAnywhere = buildAnywhere)
        _state.update { it.copy(rulesetUnitClasses = it.rulesetUnitClasses + (id to info)) }
    }

    @Suppress("unused")
    fun onRulesetUnit(
        id: Int,
        name: String,
        cost: Int,
        atk: Int,
        def: Int,
        hp: Int,
        moveRate: Int,
        obsoletedBy: Int = -1,
        unitClassId: Int = -1,
        noBuild: Boolean = false,
        barbarianOnly: Boolean = false,
        uniqueUnit: Boolean = false,
        requiresNuke: Boolean = false,
        reqInts: IntArray = intArrayOf()
    ) {
        val cleanName = FreecivStrings.stripIntlQualifier(name)
        val reqs = decodeReqs(reqInts)
        val techReqId = reqs.firstOrNull { it.kind == FreecivReqKinds.ADVANCE && it.present && it.value > 0 }?.value ?: -1
        val info = RulesetUnitInfo(
            id = id,
            name = cleanName,
            visualId = VoxelUnitId.fromFreecivRuleName(cleanName),
            buildCost = cost,
            attack = atk,
            defense = def,
            hp = hp,
            moveRate = moveRate,
            techReqId = techReqId,
            obsoletedById = obsoletedBy,
            unitClassId = unitClassId,
            noBuild = noBuild,
            barbarianOnly = barbarianOnly,
            uniqueUnit = uniqueUnit,
            requiresNukeEnabled = requiresNuke || (id in pendingNukeUnitIds),
            canFoundCity = id in pendingCitiesUnitIds,
            buildReqs = reqs
        )
        _state.update { it.copy(rulesetUnits = it.rulesetUnits + (id to info)) }
    }

    @Suppress("unused")
    fun onRulesetBuilding(
        id: Int,
        name: String,
        cost: Int,
        upkeep: Int,
        isWonder: Boolean,
        genus: Int = FreecivBuildingGenus.IMPROVEMENT,
        reqInts: IntArray = intArrayOf(),
        obsInts: IntArray = intArrayOf(),
        helpText: String = ""
    ) {
        val cleanName = FreecivStrings.stripIntlQualifier(name)
        val reqs = decodeReqs(reqInts)
        val obsReqs = decodeReqs(obsInts)
        val techReqId = reqs.firstOrNull { it.kind == FreecivReqKinds.ADVANCE && it.present && it.value > 0 }?.value ?: -1
        val info = RulesetBuildingInfo(
            id = id,
            name = cleanName,
            buildCost = cost,
            upkeep = upkeep,
            isWonder = isWonder,
            techReqId = techReqId,
            helpText = helpText,
            genus = genus,
            isSpacePart = id in pendingSpaceBuildingIds,
            reqs = reqs,
            obsReqs = obsReqs
        )
        _state.update { it.copy(rulesetBuildings = it.rulesetBuildings + (id to info)) }
    }

    @Suppress("unused")
    fun onRulesetEffectInfo(effectType: Int, reqInts: IntArray) {
        val reqs = decodeReqs(reqInts)
        val imprIds = reqs.filter { it.kind == FreecivReqKinds.IMPROVEMENT && it.present && it.value >= 0 }
            .map { it.value }
            .toSet()
        if (imprIds.isEmpty()) return
        when (effectType) {
            EFFECT_ENABLE_NUKE -> {
                _state.update { it.copy(nukeEnablingBuildingIds = it.nukeEnablingBuildingIds + imprIds) }
            }
            EFFECT_ENABLE_SPACE -> {
                _state.update { it.copy(spaceEnablingBuildingIds = it.spaceEnablingBuildingIds + imprIds) }
            }
            EFFECT_SS_STRUCTURAL, EFFECT_SS_COMPONENT, EFFECT_SS_MODULE -> {
                pendingSpaceBuildingIds.addAll(imprIds)
                _state.update { st ->
                    val updated = st.rulesetBuildings.toMutableMap()
                    for (bid in imprIds) {
                        updated[bid]?.let { updated[bid] = it.copy(isSpacePart = true) }
                    }
                    st.copy(rulesetBuildings = updated)
                }
            }
        }
    }

    @Suppress("unused")
    fun onUnitNukeFlag(unitId: Int) {
        pendingNukeUnitIds.add(unitId)
        _state.update { st ->
            val existing = st.rulesetUnits[unitId] ?: return@update st
            st.copy(rulesetUnits = st.rulesetUnits + (unitId to existing.copy(requiresNukeEnabled = true)))
        }
    }

    @Suppress("unused")
    fun onUnitCitiesFlag(unitId: Int) {
        pendingCitiesUnitIds.add(unitId)
        _state.update { st ->
            val existing = st.rulesetUnits[unitId] ?: return@update st
            st.copy(rulesetUnits = st.rulesetUnits + (unitId to existing.copy(canFoundCity = true)))
        }
    }

    @Suppress("unused")
    fun onRulesetTech(id: Int, name: String, req1: Int, req2: Int, cost: Int) {
        val cleanName = FreecivStrings.stripIntlQualifier(name)
        val info = RulesetTechInfo(id, cleanName, req1, req2, max(1, cost))
        _state.update { it.copy(rulesetTechs = it.rulesetTechs + (id to info)) }
    }

    @Suppress("unused")
    fun onRulesetGovernment(id: Int, name: String) {
        val cleanName = FreecivStrings.stripIntlQualifier(name)
        _state.update { st ->
            val updatedPlayers = st.players.mapValues { (_, p) ->
                if (p.governmentId == id) p.copy(government = cleanName) else p
            }
            st.copy(
                rulesetGovernments = st.rulesetGovernments + (id to cleanName),
                players = updatedPlayers
            )
        }
    }

    @Suppress("unused")
    fun onRulesetStyle(id: Int, name: String, ruleName: String) {
        val info = RulesetStyleInfo(
            id = id,
            name = FreecivStrings.stripIntlQualifier(name),
            ruleName = FreecivStrings.stripIntlQualifier(ruleName)
        )
        _state.update { it.copy(rulesetStyles = it.rulesetStyles + (id to info)) }
    }

    @Suppress("unused")
    fun onRulesetNation(
        id: Int,
        ruleName: String,
        adjective: String,
        plural: String,
        graphicStr: String,
        styleId: Int,
        leaderNames: Array<String>,
        leaderIsMale: BooleanArray,
        isPlayable: Boolean,
        barbarianType: Int,
        setIds: IntArray
    ) {
        val leaders = leaderNames.mapIndexed { idx, raw ->
            NationLeaderInfo(
                name = FreecivStrings.stripIntlQualifier(raw),
                isMale = leaderIsMale.getOrElse(idx) { true }
            )
        }.filter { it.name.isNotBlank() }
        val cleanAdj = FreecivStrings.stripIntlQualifier(adjective)
        val cleanRule = FreecivStrings.stripIntlQualifier(ruleName)
        val cleanPlural = FreecivStrings.stripIntlQualifier(plural)
        val pickable = pendingNationPickable[id] ?: (isPlayable && barbarianType == 0)
        val info = RulesetNationInfo(
            id = id,
            ruleName = cleanRule,
            adjective = cleanAdj,
            plural = cleanPlural,
            graphicStr = graphicStr,
            styleId = styleId,
            leaders = leaders,
            isPlayable = isPlayable,
            barbarianType = barbarianType,
            isPickable = pickable,
            setIds = setIds.toSet()
        )
        _state.update { st ->
            val updatedPlayers = st.players.mapValues { (_, p) ->
                if (p.nationId == id) p.copy(nationName = cleanAdj) else p
            }
            st.copy(
                rulesetNations = st.rulesetNations + (id to info),
                players = updatedPlayers
            )
        }
    }

    @Suppress("unused")
    fun onNationAvailability(pickable: BooleanArray, nationsetChange: Boolean) {
        for (i in pickable.indices) {
            pendingNationPickable[i] = pickable[i]
        }
        _state.update { st ->
            if (st.rulesetNations.isEmpty()) return@update st
            val updated = st.rulesetNations.mapValues { (id, info) ->
                val isAvail = if (id in pickable.indices) pickable[id] else info.isPickable
                info.copy(isPickable = isAvail)
            }
            st.copy(rulesetNations = updated)
        }
    }

    @Suppress("unused")
    fun onCityNameSuggestion(unitId: Int, name: String) {
        val clean = FreecivStrings.stripIntlQualifier(name).trim()
        if (clean.isBlank()) return
        _state.update { st ->
            st.copy(cityNameSuggestions = st.cityNameSuggestions + (unitId to clean))
        }
    }

    @Suppress("unused")
    fun onResearchInfo(id: Int, researching: Int, bulbs: Int, cost: Int, inventions: String) {
        val known = buildSet {
            inventions.forEachIndexed { idx, ch ->
                if (ch == '2') add(idx)
            }
        }
        val safeCost = max(1, cost)
        if (known.isNotEmpty()) pendingKnownTechs[id] = known
        pendingResearch[id] = Triple(researching, bulbs, safeCost)
        _state.update { st ->
            val existing = st.players[id]
            if (existing != null) {
                val updatedPlayer = existing.copy(
                    researchTechId = researching,
                    researchBulbs = bulbs,
                    researchCost = safeCost,
                    knownTechIds = if (known.isNotEmpty()) known else existing.knownTechIds
                )
                st.copy(players = st.players + (id to updatedPlayer))
            } else {
                st
            }
        }
    }

    @Suppress("unused")
    fun onDiplstate(plr1: Int, plr2: Int, diplstateType: Int) {
        val pact = when (diplstateType) {
            1 -> DiplomacyPact.WAR
            2 -> DiplomacyPact.CEASEFIRE
            3 -> DiplomacyPact.PEACE
            4, 6 -> DiplomacyPact.ALLIANCE
            else -> DiplomacyPact.NEUTRAL
        }
        pendingDiplstate.getOrPut(plr1) { mutableMapOf() }[plr2] = pact
        pendingDiplstate.getOrPut(plr2) { mutableMapOf() }[plr1] = pact
        _state.update { st ->
            val p1 = st.players[plr1]
            val p2 = st.players[plr2]
            val updated = st.players.toMutableMap()
            if (p1 != null) updated[plr1] = p1.copy(diplomacy = p1.diplomacy + (plr2 to pact))
            if (p2 != null) updated[plr2] = p2.copy(diplomacy = p2.diplomacy + (plr1 to pact))
            st.copy(players = updated)
        }
    }

    @Suppress("unused")
    fun onPlayerInfo(
        id: Int,
        name: String,
        nation: String,
        isHuman: Boolean,
        isAlive: Boolean,
        isReady: Boolean,
        gold: Int,
        tax: Int,
        science: Int,
        luxury: Int,
        researching: Int,
        bulbs: Int,
        techCost: Int,
        score: Int,
        governmentId: Int = -1,
        nationId: Int = -1,
        isBarbarian: Boolean = false,
        styleId: Int = 0
    ) {
        val palette = intArrayOf(0xC62828, 0x1565C0, 0x2E7D32, 0xD97706, 0x6A1B9A, 0x00838F)
        val cleanName = FreecivStrings.stripIntlQualifier(name)
        val cleanNation = FreecivStrings.stripIntlQualifier(nation)
        _state.update { st ->
            val prev = st.players[id]
            val pr = pendingResearch[id]
            val effTech = if (researching >= 0) researching else (pr?.first ?: 0)
            val effBulbs = if (bulbs > 0) bulbs else (pr?.second ?: 0)
            val effCost = if (techCost > 0) techCost else (pr?.third ?: 20)
            val known = prev?.knownTechIds?.takeIf { it.isNotEmpty() } ?: pendingKnownTechs[id].orEmpty()
            val dipl = prev?.diplomacy?.takeIf { it.isNotEmpty() } ?: pendingDiplstate[id]?.toMap().orEmpty()
            val resolvedGov = st.rulesetGovernments[governmentId] ?: prev?.government ?: "Despotism"
            val resolvedNation = if (nationId < 0) {
                "Random"
            } else {
                st.rulesetNations[nationId]?.adjective ?: cleanNation
            }
            val p = ClientPlayer(
                id = id,
                name = cleanName,
                nationName = resolvedNation,
                colorHex = palette[(id and 0x7FFFFFFF) % palette.size],
                isHuman = isHuman,
                isAlive = isAlive,
                isReady = isReady,
                gold = gold,
                taxRate = tax,
                scienceRate = science,
                luxuryRate = luxury,
                researchTechId = effTech,
                researchBulbs = effBulbs,
                researchCost = max(1, effCost),
                knownTechIds = known,
                score = score,
                government = resolvedGov,
                diplomacy = dipl,
                governmentId = governmentId,
                nationId = nationId,
                isBarbarian = isBarbarian,
                styleId = styleId
            )
            st.copy(players = st.players + (id to p))
        }
    }

    @Suppress("unused")
    fun onPlayerRemoved(id: Int) {
        _state.update { st ->
            st.copy(players = st.players - id)
        }
    }

    @Suppress("unused")
    fun onCityInfo(
        id: Int,
        name: String,
        owner: Int,
        tileIdx: Int,
        size: Int,
        foodStock: Int,
        foodNeed: Int,
        shieldStock: Int,
        prodCost: Int,
        prodIsUnit: Boolean,
        prodKind: Int,
        surplusFood: Int,
        surplusShields: Int,
        trade: Int,
        goldPerTurn: Int,
        sciencePerTurn: Int,
        luxuryPerTurn: Int,
        happy: Int,
        content: Int,
        unhappy: Int,
        isShortInfo: Boolean = false,
        builtBuildings: IntArray = intArrayOf()
    ) {
        val cleanCityName = FreecivStrings.stripIntlQualifier(name)
        _state.update { cur ->
            val w = max(1, cur.mapWidth)
            val prev = cur.cities[id]
            val buildingSet = builtBuildings.toSet()
            val prodName = if (prodIsUnit) {
                cur.rulesetUnits[prodKind]?.name ?: "Unit #$prodKind"
            } else {
                cur.rulesetBuildings[prodKind]?.name ?: "Building #$prodKind"
            }
            val city = if (isShortInfo && prev != null) {
                prev.copy(
                    name = cleanCityName,
                    ownerId = owner,
                    x = tileIdx % w,
                    y = tileIdx / w,
                    size = size,
                    buildings = if (buildingSet.isNotEmpty()) buildingSet else prev.buildings
                )
            } else {
                ClientCity(
                    id = id,
                    name = cleanCityName,
                    ownerId = owner,
                    x = tileIdx % w,
                    y = tileIdx / w,
                    size = size,
                    foodStock = foodStock,
                    foodNeed = max(1, foodNeed),
                    shieldStock = shieldStock,
                    prodCost = max(1, prodCost),
                    prodName = prodName,
                    prodIsUnit = prodIsUnit,
                    prodKindId = prodKind,
                    surplusFood = surplusFood,
                    surplusShields = surplusShields,
                    tradeTotal = trade,
                    goldPerTurn = goldPerTurn,
                    sciencePerTurn = sciencePerTurn,
                    luxuryPerTurn = luxuryPerTurn,
                    happyCitizens = happy,
                    contentCitizens = content,
                    unhappyCitizens = unhappy,
                    buildings = buildingSet,
                    workedOffsets = prev?.workedOffsets ?: emptySet(),
                    isShortInfo = isShortInfo
                )
            }
            val updatedTiles = cur.tiles.toMutableList()
            if (tileIdx in updatedTiles.indices) {
                val t = updatedTiles[tileIdx]
                updatedTiles[tileIdx] = t.copy(
                    cityId = id,
                    visualTile = TerrainMapper.mapTerrainNameToVoxel(
                        t.terrainName,
                        hasCity = true,
                        citySize = city.size,
                        hasIrrigation = VoxelExtraId.IRRIGATION in t.extras,
                        hasFarmland = VoxelExtraId.FARMLAND in t.extras
                    )
                )
            }
            cur.copy(cities = cur.cities + (id to city), tiles = updatedTiles)
        }
    }

    @Suppress("unused")
    fun onUnitInfo(id: Int, owner: Int, typeId: Int, tileIdx: Int, hp: Int, movesLeft: Int, activity: Int) {
        _state.update { st ->
            val w = max(1, st.mapWidth)
            val rUnit = st.rulesetUnits[typeId]
            val name = rUnit?.name ?: "Warriors"
            val order = UnitOrderType.fromFreecivActivity(activity)
            val tx = if (tileIdx >= 0) tileIdx % w else 0
            val ty = if (tileIdx >= 0) tileIdx / w else 0
            val u = ClientUnit(
                id = id,
                ownerId = owner,
                typeId = typeId,
                typeName = name,
                visualId = rUnit?.visualId ?: VoxelUnitId.fromFreecivRuleName(name),
                x = tx,
                y = ty,
                hp = hp,
                maxHp = rUnit?.hp ?: 10,
                movesLeft = movesLeft,
                maxMoves = rUnit?.moveRate ?: 3,
                order = order
            )
            st.copy(units = st.units + (id to u))
        }
    }

    @Suppress("unused")
    fun onUnitRemoved(unitId: Int) {
        _state.update {
            it.copy(
                units = it.units - unitId,
                cityNameSuggestions = it.cityNameSuggestions - unitId
            )
        }
    }

    @Suppress("unused")
    fun onCityRemoved(cityId: Int) {
        _state.update { st ->
            val removedCity = st.cities[cityId]
            val updatedTiles = if (removedCity != null && st.mapWidth > 0) {
                val idx = removedCity.y * st.mapWidth + removedCity.x
                if (idx in st.tiles.indices) {
                    st.tiles.toMutableList().apply {
                        val t = this[idx]
                        this[idx] = t.copy(
                            cityId = null,
                            visualTile = TerrainMapper.mapTerrainNameToVoxel(
                                t.terrainName,
                                hasCity = false,
                                hasIrrigation = VoxelExtraId.IRRIGATION in t.extras,
                                hasFarmland = VoxelExtraId.FARMLAND in t.extras
                            )
                        )
                    }
                } else st.tiles
            } else st.tiles
            st.copy(cities = st.cities - cityId, tiles = updatedTiles)
        }
    }

    @Suppress("unused")
    fun onChatMessage(message: String, tileIdx: Int) {
        val st = _state.value
        val w = max(1, st.mapWidth)
        val coords = if (tileIdx >= 0 && st.mapWidth > 0) (tileIdx % w) to (tileIdx / w) else null
        _state.update { cur ->
            cur.copy(
                messages = (cur.messages + GameMessage(msgSeq++, cur.turn, message, coords?.first, coords?.second)).takeLast(120)
            )
        }
    }

    @Suppress("unused")
    fun onDisconnected(reason: String) {
        _state.update {
            it.copy(
                connectionPhase = ConnectionPhase.DISCONNECTED,
                statusBanner = reason.ifBlank { "Connection closed" }
            )
        }
    }

    private fun decodeReqs(reqInts: IntArray): List<BuildRequirement> {
        val count = reqInts.size / 4
        if (count <= 0) return emptyList()
        val list = ArrayList<BuildRequirement>(count)
        for (i in 0 until count) {
            val base = i * 4
            list.add(
                BuildRequirement(
                    kind = reqInts[base],
                    value = reqInts[base + 1],
                    range = reqInts[base + 2],
                    present = reqInts[base + 3] != 0
                )
            )
        }
        return list
    }

    private fun formatYear(year: Int): String = if (year < 0) "${-year} BC" else "$year AD"

    private external fun nativeConnect(host: String, port: Int, playerName: String): Boolean
    private external fun nativeDisconnect()
    private external fun nativeSendChat(message: String)
    private external fun nativeSendReady(playerNo: Int, ready: Boolean)
    private external fun nativeSendUnitMove(unitId: Int, destTile: Int)
    private external fun nativeSendUnitAction(actorId: Int, targetId: Int, actionType: Int, subTargetId: Int, name: String)
    private external fun nativeSendUnitActivity(unitId: Int, activity: Int, targetExtra: Int)
    private external fun nativeSendUnitSsa(unitId: Int, agent: Int)
    private external fun nativeSendCityChange(cityId: Int, prodKind: Int, prodValue: Int)
    private external fun nativeSendCityBuy(cityId: Int)
    private external fun nativeSendCityWorker(cityId: Int, tileIdx: Int, assign: Boolean)
    private external fun nativeSendCityRename(cityId: Int, newName: String)
    private external fun nativeSendResearch(techId: Int)
    private external fun nativeSendRates(tax: Int, science: Int, luxury: Int)
    private external fun nativeSendDiplomacy(targetPlayerId: Int, pactOrdinal: Int)
    private external fun nativeSendTurnDone(turn: Int)
    private external fun nativeSendCityNameSuggestionReq(unitId: Int)
    private external fun nativeSendSelectNation(playerNo: Int, nationId: Int, leaderName: String, isMale: Boolean, styleId: Int)

    private companion object {
        const val MAX_PLAYER_SLOTS = 512
        const val EFFECT_ENABLE_NUKE = 4
        const val EFFECT_ENABLE_SPACE = 5
        const val EFFECT_SS_STRUCTURAL = 32
        const val EFFECT_SS_COMPONENT = 33
        const val EFFECT_SS_MODULE = 34
    }
}
