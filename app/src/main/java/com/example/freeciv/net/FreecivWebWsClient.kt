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
import com.example.freeciv.model.FreecivReqRanges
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.max

/**
 * WebSocket + JSON packet client compatible with latest stable Freeciv-web / freeciv-proxy servers.
 */
class FreecivWebWsClient : FreecivTransport {
    override val protocol: ProtocolType = ProtocolType.FREECIV_WEB_WS

    private val _state = MutableStateFlow(ClientGameState(activeProtocol = ProtocolType.FREECIV_WEB_WS))
    override val state: StateFlow<ClientGameState> = _state.asStateFlow()

    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var msgSeq = 1L
    private var myConnId = -1
    private var nuclearUnitFlagId = -1
    private var citiesUnitFlagId = -1
    private val pendingKnownTechs = mutableMapOf<Int, Set<Int>>()
    private val pendingResearch = mutableMapOf<Int, Triple<Int, Int, Int>>()
    private val pendingDiplstate = mutableMapOf<Int, MutableMap<Int, DiplomacyPact>>()
    private val pendingNukeUnitIds = mutableSetOf<Int>()
    private val pendingCitiesUnitIds = mutableSetOf<Int>()
    private val pendingSpaceBuildingIds = mutableSetOf<Int>()
    private val pendingNationPickable = mutableMapOf<Int, Boolean>()

    override suspend fun connect(host: String, port: Int, playerName: String, wsPath: String) {
        disconnect()
        val scheme = if (port == 443) "wss" else "ws"
        val normalizedPath = if (wsPath.startsWith("/")) wsPath else "/$wsPath"
        val url = if (host.startsWith("ws://") || host.startsWith("wss://")) {
            host
        } else {
            "$scheme://$host:$port$normalizedPath"
        }

        _state.update {
            it.copy(
                connectionPhase = ConnectionPhase.CONNECTING,
                activeProtocol = ProtocolType.FREECIV_WEB_WS,
                connectedHost = host,
                connectedPort = port,
                statusBanner = "Connecting via WebSocket to $url..."
            )
        }

        val req = Request.Builder().url(url).build()
        webSocket = http.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val joinPacket = JSONObject().apply {
                    put("pid", FreecivPacketIds.SERVER_JOIN_REQ)
                    put("username", playerName)
                    put("capability", "+Freeciv-3.2-network Freeciv-web-json")
                    put("version_label", "-3.2.7")
                    put("major_version", 3)
                    put("minor_version", 2)
                    put("patch_version", 7)
                }
                webSocket.send(joinPacket.toString())
                _state.update {
                    it.copy(statusBanner = "WebSocket open, authenticating as $playerName...")
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingJson(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                _state.update {
                    it.copy(
                        connectionPhase = ConnectionPhase.DISCONNECTED,
                        statusBanner = "Disconnected ($code): $reason"
                    )
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _state.update {
                    it.copy(
                        connectionPhase = ConnectionPhase.ERROR,
                        statusBanner = "WebSocket error: ${t.message ?: "Connection failed"}"
                    )
                }
            }
        })
    }

    override fun disconnect() {
        webSocket?.close(1000, "Client closed")
        webSocket = null
        myConnId = -1
        nuclearUnitFlagId = -1
        citiesUnitFlagId = -1
        pendingKnownTechs.clear()
        pendingResearch.clear()
        pendingDiplstate.clear()
        pendingNukeUnitIds.clear()
        pendingCitiesUnitIds.clear()
        pendingSpaceBuildingIds.clear()
        pendingNationPickable.clear()
        _state.value = ClientGameState(
            activeProtocol = ProtocolType.FREECIV_WEB_WS,
            connectionPhase = ConnectionPhase.DISCONNECTED,
            statusBanner = "Disconnected",
            myPlayerId = -1
        )
    }

    private fun sendJsonPacket(obj: JSONObject) {
        webSocket?.send(obj.toString())
    }

    override fun sendChatOrCommand(text: String) {
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.CHAT_MSG_REQ)
            put("message", text)
        })
    }

    override fun setPlayerReady(ready: Boolean) {
        val pid = _state.value.myPlayerId
        if (pid < 0) return
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.PLAYER_READY)
            put("is_ready", ready)
            put("player_no", pid)
        })
    }

    override fun selectNation(playerNo: Int, nationId: Int, leaderName: String, isMale: Boolean, styleId: Int) {
        val targetPlayer = if (playerNo >= 0) playerNo else _state.value.myPlayerId
        if (targetPlayer < 0) return
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.NATION_SELECT_REQ)
            put("player_no", targetPlayer)
            put("nation_no", nationId)
            put("is_male", isMale)
            put("name", leaderName)
            put("style", if (styleId >= 0) styleId else 0)
        })
    }

    override fun moveUnitStep(unitId: Int, targetX: Int, targetY: Int) {
        val st = _state.value
        val unit = st.units[unitId] ?: return
        val w = max(1, st.mapWidth)
        val h = max(1, st.mapHeight)
        val step = MapTopology.nearestStep(
            srcX = unit.x,
            srcY = unit.y,
            dstX = targetX,
            dstY = targetY,
            xsize = w,
            ysize = h,
            topologyId = st.topologyId,
            wrapId = st.wrapId
        ) ?: return
        val tileIdx = step.nextY * w + step.nextX
        val ordersArr = JSONArray().apply {
            put(JSONObject().apply {
                put("order", 3) // ORDER_ACTION_MOVE
                put("dir", step.dir8)
                put("activity", 20)
                put("target", -1)
                put("sub_target", -1)
                put("action", 255)
            })
        }
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.UNIT_ORDERS)
            put("unit_id", unitId)
            put("src_tile", unit.y * w + unit.x)
            put("dest_tile", tileIdx)
            put("length", 1)
            put("repeat", false)
            put("vigilant", false)
            put("orders", ordersArr)
        })
    }

    override fun unitFoundCity(unitId: Int, cityName: String) {
        val unit = _state.value.units[unitId] ?: return
        val w = max(1, _state.value.mapWidth)
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.UNIT_DO_ACTION)
            put("actor_id", unitId)
            put("target_id", unit.y * w + unit.x)
            put("sub_tgt_id", -1)
            put("action_type", FreecivActionIds.FOUND_CITY)
            put("name", cityName)
        })
    }

    override fun requestCityNameSuggestion(unitId: Int) {
        if (unitId <= 0) return
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.CITY_NAME_SUGGESTION_REQ)
            put("unit_id", unitId)
        })
    }

    override fun unitDoAction(unitId: Int, actionId: Int, targetX: Int, targetY: Int, subTargetId: Int, name: String) {
        val w = max(1, _state.value.mapWidth)
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.UNIT_DO_ACTION)
            put("actor_id", unitId)
            put("target_id", targetY * w + targetX)
            put("action_type", actionId)
            put("sub_tgt_id", if (subTargetId < -1) -1 else subTargetId)
            if (name.isNotBlank()) put("name", name)
        })
    }

    override fun unitDoActionOnTarget(unitId: Int, targetId: Int, actionId: Int, subTargetId: Int, name: String) {
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.UNIT_DO_ACTION)
            put("actor_id", unitId)
            put("target_id", targetId)
            put("action_type", actionId)
            put("sub_tgt_id", if (subTargetId < -1) -1 else subTargetId)
            if (name.isNotBlank()) put("name", name)
        })
    }

    override fun unitSetActivity(unitId: Int, activityCode: Int, targetExtra: Int) {
        if (activityCode == FreecivActivityCodes.EXPLORE) {
            unitSetSsa(unitId, FreecivSsaAgents.AUTOEXPLORE)
            return
        }
        if (activityCode == FreecivActivityCodes.IDLE) {
            unitSetSsa(unitId, FreecivSsaAgents.NONE)
        }
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.UNIT_CHANGE_ACTIVITY)
            put("unit_id", unitId)
            put("activity", activityCode)
            put("target", if (targetExtra < -1) -1 else targetExtra)
        })
    }

    override fun unitSetSsa(unitId: Int, ssaCode: Int) {
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.UNIT_SERVER_SIDE_AGENT_SET)
            put("unit_id", unitId)
            put("agent", ssaCode)
        })
    }

    override fun unitDisband(unitId: Int, recover: Boolean) {
        val act = if (recover) FreecivActionIds.DISBAND_UNIT_RECOVER else FreecivActionIds.DISBAND_UNIT
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.UNIT_DO_ACTION)
            put("actor_id", unitId)
            put("target_id", unitId)
            put("sub_tgt_id", -1)
            put("action_type", act)
        })
    }

    override fun cityChangeProduction(cityId: Int, isUnit: Boolean, kindId: Int) {
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.CITY_CHANGE)
            put("city_id", cityId)
            put("production_kind", if (isUnit) 1 else 0)
            put("production_value", kindId)
        })
    }

    override fun cityBuyProduction(cityId: Int) {
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.CITY_BUY)
            put("city_id", cityId)
        })
    }

    override fun cityToggleWorker(cityId: Int, offsetX: Int, offsetY: Int, assign: Boolean) {
        val st = _state.value
        val city = st.cities[cityId] ?: return
        val w = max(1, st.mapWidth)
        val h = max(1, st.mapHeight)
        val (tx, ty) = MapTopology.wrapNativeCoerced(city.x + offsetX, city.y + offsetY, w, h, st.wrapId)
        sendJsonPacket(JSONObject().apply {
            put("pid", if (assign) FreecivPacketIds.CITY_MAKE_WORKER else FreecivPacketIds.CITY_MAKE_SPECIALIST)
            put("city_id", cityId)
            put("tile", ty * w + tx)
        })
    }

    override fun cityRename(cityId: Int, newName: String) {
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.CITY_RENAME)
            put("city_id", cityId)
            put("name", newName)
        })
    }

    override fun setResearchTech(techId: Int) {
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.PLAYER_RESEARCH)
            put("tech", techId)
        })
    }

    override fun setTaxRates(tax: Int, science: Int, luxury: Int) {
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.PLAYER_RATES)
            put("tax", tax)
            put("luxury", luxury)
            put("science", science)
        })
    }

    override fun sendDiplomacyAction(targetPlayerId: Int, pact: DiplomacyPact) {
        if (pact == DiplomacyPact.WAR) {
            sendJsonPacket(JSONObject().apply {
                put("pid", FreecivPacketIds.DIPLOMACY_CANCEL_PACT)
                put("other_player_id", targetPlayerId)
                put("clause", 1) // CLAUSE_PEACE
            })
        } else {
            sendJsonPacket(JSONObject().apply {
                put("pid", FreecivPacketIds.DIPLOMACY_INIT_MEETING_REQ)
                put("counterpart", targetPlayerId)
            })
            val clauseType = when (pact) {
                DiplomacyPact.ALLIANCE -> 2
                DiplomacyPact.PEACE -> 1
                else -> 0
            }
            sendJsonPacket(JSONObject().apply {
                put("pid", FreecivPacketIds.DIPLOMACY_CREATE_CLAUSE_REQ)
                put("counterpart", targetPlayerId)
                put("giver", targetPlayerId)
                put("type", clauseType)
                put("value", 0)
            })
            sendJsonPacket(JSONObject().apply {
                put("pid", FreecivPacketIds.DIPLOMACY_ACCEPT_TREATY_REQ)
                put("counterpart", targetPlayerId)
            })
        }
    }

    override fun sendTurnDone() {
        _state.update { it.copy(turnDoneSent = true) }
        sendJsonPacket(JSONObject().apply {
            put("pid", FreecivPacketIds.PLAYER_PHASE_DONE)
            put("turn", _state.value.turn)
        })
    }

    private fun handleIncomingJson(raw: String) {
        try {
            val trimmed = raw.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { processPacket(it) }
                }
            } else if (trimmed.startsWith("{")) {
                processPacket(JSONObject(trimmed))
            }
        } catch (_: Exception) {
        }
    }

    private fun processPacket(pkt: JSONObject) {
        val pid = pkt.optInt("pid", -1)
        when (pid) {
            FreecivPacketIds.SERVER_JOIN_REPLY -> {
                val accepted = pkt.optBoolean("you_can_join", true)
                val msg = pkt.optString("message", "")
                if (accepted) {
                    myConnId = pkt.optInt("conn_id", myConnId)
                }
                _state.update {
                    it.copy(
                        connectionPhase = if (accepted) ConnectionPhase.PREGAME_LOBBY else ConnectionPhase.ERROR,
                        statusBanner = if (accepted) "Joined Freeciv-web lobby" else "Rejected: $msg"
                    )
                }
            }

            FreecivPacketIds.CONN_INFO -> {
                val cid = pkt.optInt("id", -1)
                val established = pkt.optBoolean("established", false)
                val observer = pkt.optBoolean("observer", false)
                val playerNo = pkt.optInt("player_num", -1)
                if (cid == myConnId && established && !observer && playerNo >= 0) {
                    _state.update {
                        it.copy(
                            myPlayerId = playerNo,
                            connectionPhase = if (it.connectionPhase == ConnectionPhase.CONNECTING) ConnectionPhase.PREGAME_LOBBY else it.connectionPhase
                        )
                    }
                }
            }

            FreecivPacketIds.MAP_INFO -> {
                val w = max(1, pkt.optInt("xsize", 16))
                val h = max(1, pkt.optInt("ysize", 16))
                val topo = pkt.optInt("topology_id", 0)
                val wrap = pkt.optInt("wrap_id", 1)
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
                        topologyId = topo,
                        wrapId = wrap,
                        tiles = nextTiles
                    )
                }
            }

            FreecivPacketIds.GAME_INFO -> {
                val turn = pkt.optInt("turn", _state.value.turn)
                val year = pkt.optInt("year", _state.value.year)
                val cityMinDist = pkt.optInt("citymindist", -1)
                val wondersArr = pkt.optJSONArray("great_wonder_owners")
                val wonders = if (wondersArr != null) {
                    buildMap<Int, Int> {
                        for (i in 0 until wondersArr.length()) {
                            val owner = wondersArr.optInt(i, -1)
                            when {
                                owner == -2 || owner == 129 || owner == 161 || owner == 513 -> put(i, -2)
                                owner in 0..127 -> put(i, owner)
                            }
                        }
                    }
                } else null
                val globalTechs = if (pkt.has("global_advances")) parseBitVectorIndices(pkt, "global_advances") else null
                _state.update {
                    it.copy(
                        connectionPhase = if (it.mapWidth > 0 && turn > 0) ConnectionPhase.RUNNING else it.connectionPhase,
                        turn = turn,
                        year = year,
                        turnDoneSent = false,
                        cityMinDist = if (cityMinDist > 0) cityMinDist else it.cityMinDist,
                        greatWonderOwners = wonders ?: it.greatWonderOwners,
                        globalKnownTechIds = globalTechs ?: it.globalKnownTechIds
                    )
                }
            }

            FreecivPacketIds.NEW_YEAR -> {
                val turn = pkt.optInt("turn", _state.value.turn)
                val year = pkt.optInt("year", _state.value.year)
                _state.update { it.copy(turn = turn, year = year, turnDoneSent = false) }
            }

            FreecivPacketIds.TILE_INFO -> {
                _state.update { st ->
                    val w = max(1, st.mapWidth)
                    val tileIdx = pkt.optInt("tile", -1)
                    if (tileIdx !in st.tiles.indices) return@update st
                    val tx = tileIdx % w
                    val ty = tileIdx / w
                    val terId = pkt.optInt("terrain", 0)
                    val rTer = st.rulesetTerrains[terId]
                    val terName = rTer?.name ?: FreecivStrings.stripIntlQualifier(pkt.optString("terrain_name", "Grassland"))
                    val knownVal = pkt.optInt("known", 2)
                    val vis = when (knownVal) {
                        0 -> TileVisibility.UNEXPLORED
                        1 -> TileVisibility.FOGGED
                        else -> TileVisibility.VISIBLE
                    }
                    val owner = pkt.optInt("owner", -1).let { if (it in 0 until 512) it else null }
                    val pktCityId = pkt.optInt("city_id", -1).let { if (it <= 0) null else it }
                    val cityId = pktCityId
                        ?: st.tiles[tileIdx].cityId
                        ?: st.cities.values.firstOrNull { it.x == tx && it.y == ty }?.id
                    val city = cityId?.let { st.cities[it] }
                    val rawExtras = if (pkt.has("extras")) parseBitVectorIndices(pkt, "extras") else emptySet()
                    val extras = mutableSetOf<VoxelExtraId>()
                    if (pkt.optBoolean("road", false)) extras.add(VoxelExtraId.ROAD)
                    if (pkt.optBoolean("railroad", false)) extras.add(VoxelExtraId.RAILROAD)
                    if (pkt.optBoolean("irrigation", false)) extras.add(VoxelExtraId.IRRIGATION)
                    if (pkt.optBoolean("mine", false)) extras.add(VoxelExtraId.MINE)
                    if (pkt.optBoolean("river", false)) extras.add(VoxelExtraId.RIVER)
                    for (eid in rawExtras) {
                        when (st.rulesetExtraNames[eid]?.lowercase()) {
                            "road" -> extras.add(VoxelExtraId.ROAD)
                            "railroad", "maglev" -> extras.add(VoxelExtraId.RAILROAD)
                            "irrigation" -> extras.add(VoxelExtraId.IRRIGATION)
                            "mine", "oil well" -> extras.add(VoxelExtraId.MINE)
                            "river" -> extras.add(VoxelExtraId.RIVER)
                            "fortress", "fort" -> extras.add(VoxelExtraId.FORTRESS)
                            "airbase", "airstrip" -> extras.add(VoxelExtraId.AIRBASE)
                            "farmland" -> extras.add(VoxelExtraId.FARMLAND)
                        }
                    }

                    val visual = TerrainMapper.mapTerrainNameToVoxel(
                        terName,
                        hasCity = city != null,
                        citySize = city?.size ?: 0,
                        hasIrrigation = VoxelExtraId.IRRIGATION in extras,
                        hasFarmland = VoxelExtraId.FARMLAND in extras
                    )
                    val updated = st.tiles.toMutableList()
                    updated[tileIdx] = MapTileState(
                        x = tx, y = ty,
                        terrainId = terId,
                        terrainName = terName,
                        visualTile = visual,
                        extras = extras,
                        ownerPlayerId = owner,
                        cityId = cityId,
                        visibility = vis,
                        foodYield = rTer?.food ?: 1,
                        shieldYield = rTer?.shield ?: 1,
                        tradeYield = rTer?.trade ?: 1,
                        rawExtraIds = rawExtras
                    )
                    st.copy(tiles = updated)
                }
            }

            FreecivPacketIds.RULESET_TERRAIN_FLAG -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val name = FreecivStrings.stripIntlQualifier(pkt.optString("name", ""))
                    if (name.isNotBlank()) {
                        _state.update { it.copy(rulesetTerrainFlagNames = it.rulesetTerrainFlagNames + (id to name)) }
                    }
                }
            }

            FreecivPacketIds.RULESET_EXTRA -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val ruleName = FreecivStrings.stripIntlQualifier(
                        pkt.optString("rule_name", "").ifBlank { pkt.optString("name", "") }
                    )
                    if (ruleName.isNotBlank()) {
                        _state.update { it.copy(rulesetExtraNames = it.rulesetExtraNames + (id to ruleName)) }
                    }
                }
            }

            FreecivPacketIds.RULESET_TERRAIN -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val name = FreecivStrings.stripIntlQualifier(pkt.optString("name", "Terrain $id"))
                    val tclass = if (pkt.has("tclass")) {
                        pkt.optInt("tclass", FreecivTerrainClass.LAND)
                    } else {
                        val lower = name.lowercase()
                        if ("ocean" in lower || "lake" in lower || "coast" in lower || "deep" in lower) {
                            FreecivTerrainClass.OCEAN
                        } else {
                            FreecivTerrainClass.LAND
                        }
                    }
                    val info = RulesetTerrainInfo(
                        id = id,
                        name = name,
                        food = pkt.optInt("food", 1),
                        shield = pkt.optInt("shield", 1),
                        trade = pkt.optInt("trade", 1),
                        moveCost = pkt.optInt("movement_cost", 1),
                        defenseBonus = pkt.optInt("defense_bonus", 0),
                        tclass = tclass,
                        nativeUnitClasses = if (pkt.has("native_to")) parseBitVectorIndices(pkt, "native_to") else emptySet(),
                        terrainFlagIds = if (pkt.has("flags")) parseBitVectorIndices(pkt, "flags") else emptySet()
                    )
                    _state.update { it.copy(rulesetTerrains = it.rulesetTerrains + (id to info)) }
                }
            }

            FreecivPacketIds.RULESET_UNIT_CLASS -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val name = FreecivStrings.stripIntlQualifier(
                        pkt.optString("name", "").ifBlank { pkt.optString("rule_name", "Class $id") }
                    )
                    val buildAnywhere = if (pkt.has("flags")) {
                        hasBitSet(pkt, "flags", UCF_BUILD_ANYWHERE)
                    } else {
                        pkt.optBoolean("build_anywhere", true)
                    }
                    val info = RulesetUnitClassInfo(id = id, name = name, buildAnywhere = buildAnywhere)
                    _state.update { it.copy(rulesetUnitClasses = it.rulesetUnitClasses + (id to info)) }
                }
            }

            FreecivPacketIds.RULESET_UNIT_FLAG -> {
                val id = pkt.optInt("id", -1)
                val name = FreecivStrings.stripIntlQualifier(pkt.optString("name", ""))
                if (id >= 0) {
                    if (name.equals("Nuclear", ignoreCase = true)) {
                        nuclearUnitFlagId = id
                    } else if (name.equals("Cities", ignoreCase = true)) {
                        citiesUnitFlagId = id
                    }
                }
            }

            FreecivPacketIds.RULESET_UNIT -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val name = FreecivStrings.stripIntlQualifier(pkt.optString("name", "Unit $id"))
                    val reqs = parseReqs(pkt.optJSONArray("build_reqs"))
                    val techReq = reqs.firstOrNull { it.kind == FreecivReqKinds.ADVANCE && it.present && it.value > 0 }?.value
                        ?: pkt.optInt("tech_requirement", -1).let { if (it > 0) it else -1 }
                    val flags = if (pkt.has("flags")) parseBitVectorIndices(pkt, "flags") else emptySet()
                    val requiresNuke = (nuclearUnitFlagId >= 0 && nuclearUnitFlagId in flags) || (id in pendingNukeUnitIds)
                    val canFound = (citiesUnitFlagId >= 0 && citiesUnitFlagId in flags) || (id in pendingCitiesUnitIds)
                    val info = RulesetUnitInfo(
                        id = id,
                        name = name,
                        visualId = VoxelUnitId.fromFreecivRuleName(name),
                        buildCost = pkt.optInt("build_cost", 20),
                        attack = pkt.optInt("attack_strength", 1),
                        defense = pkt.optInt("defense_strength", 1),
                        hp = pkt.optInt("hp", 10),
                        moveRate = pkt.optInt("move_rate", 3),
                        techReqId = techReq,
                        obsoletedById = pkt.optInt("obsoleted_by", -1),
                        unitClassId = pkt.optInt("unit_class_id", -1),
                        noBuild = UTYF_NOBUILD in flags,
                        barbarianOnly = UTYF_BARBARIAN_ONLY in flags,
                        uniqueUnit = UTYF_UNIQUE in flags,
                        requiresNukeEnabled = requiresNuke,
                        canFoundCity = canFound,
                        buildReqs = reqs
                    )
                    _state.update { it.copy(rulesetUnits = it.rulesetUnits + (id to info)) }
                }
            }

            FreecivPacketIds.RULESET_BUILDING -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val genus = pkt.optInt("genus", FreecivBuildingGenus.IMPROVEMENT)
                    val reqs = parseReqs(pkt.optJSONArray("reqs"))
                    val obsReqs = parseReqs(pkt.optJSONArray("obs_reqs"))
                    val techReq = reqs.firstOrNull { it.kind == FreecivReqKinds.ADVANCE && it.present && it.value > 0 }?.value
                        ?: pkt.optInt("tech_req", -1).let { if (it > 0) it else -1 }
                    val info = RulesetBuildingInfo(
                        id = id,
                        name = FreecivStrings.stripIntlQualifier(pkt.optString("name", "Building $id")),
                        buildCost = pkt.optInt("build_cost", 40),
                        upkeep = pkt.optInt("upkeep", 1),
                        isWonder = genus == FreecivBuildingGenus.GREAT_WONDER || genus == FreecivBuildingGenus.SMALL_WONDER,
                        techReqId = techReq,
                        helpText = pkt.optString("helptext", ""),
                        genus = genus,
                        isSpacePart = id in pendingSpaceBuildingIds,
                        reqs = reqs,
                        obsReqs = obsReqs
                    )
                    _state.update { it.copy(rulesetBuildings = it.rulesetBuildings + (id to info)) }
                }
            }

            FreecivPacketIds.RULESET_EFFECT -> {
                val effectType = pkt.optInt("effect_type", -1)
                val reqs = parseReqs(pkt.optJSONArray("reqs"))
                val imprIds = reqs.filter { it.kind == FreecivReqKinds.IMPROVEMENT && it.present && it.value >= 0 }
                    .map { it.value }
                    .toSet()
                if (imprIds.isNotEmpty()) {
                    when (effectType) {
                        EFFECT_ENABLE_NUKE -> _state.update { it.copy(nukeEnablingBuildingIds = it.nukeEnablingBuildingIds + imprIds) }
                        EFFECT_ENABLE_SPACE -> _state.update { it.copy(spaceEnablingBuildingIds = it.spaceEnablingBuildingIds + imprIds) }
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
            }

            FreecivPacketIds.RULESET_ACTION_ENABLER -> {
                val action = pkt.optInt("enabled_action", -1)
                if (action == FreecivActionIds.NUKE || action == FreecivActionIds.NUKE_CITY || action == FreecivActionIds.NUKE_UNITS) {
                    val actorReqs = parseReqs(pkt.optJSONArray("actor_reqs"))
                    val uids = actorReqs.filter { it.kind == FreecivReqKinds.UTYPE && it.present && it.value >= 0 }
                        .map { it.value }
                    if (uids.isNotEmpty()) {
                        pendingNukeUnitIds.addAll(uids)
                        _state.update { st ->
                            val updated = st.rulesetUnits.toMutableMap()
                            for (uid in uids) {
                                updated[uid]?.let { updated[uid] = it.copy(requiresNukeEnabled = true) }
                            }
                            st.copy(rulesetUnits = updated)
                        }
                    }
                } else if (action == FreecivActionIds.FOUND_CITY) {
                    val actorReqs = parseReqs(pkt.optJSONArray("actor_reqs"))
                    val uids = actorReqs.filter { it.kind == FreecivReqKinds.UTYPE && it.present && it.value >= 0 }
                        .map { it.value }
                    if (uids.isNotEmpty()) {
                        pendingCitiesUnitIds.addAll(uids)
                        _state.update { st ->
                            val updated = st.rulesetUnits.toMutableMap()
                            for (uid in uids) {
                                updated[uid]?.let { updated[uid] = it.copy(canFoundCity = true) }
                            }
                            st.copy(rulesetUnits = updated)
                        }
                    }
                }
            }

            FreecivPacketIds.RULESET_TECH -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val reqs = pkt.optJSONArray("research_reqs")
                    var r1 = pkt.optInt("req1", -1)
                    var r2 = pkt.optInt("req2", -1)
                    if (reqs != null && r1 < 0) {
                        for (i in 0 until reqs.length()) {
                            val reqObj = reqs.optJSONObject(i) ?: continue
                            if (reqObj.optBoolean("present", true)) {
                                val srcVal = reqObj.optInt("value", -1)
                                if (srcVal > 0) {
                                    if (r1 < 0) r1 = srcVal else if (r2 < 0) r2 = srcVal
                                }
                            }
                        }
                    }
                    val info = RulesetTechInfo(
                        id = id,
                        name = FreecivStrings.stripIntlQualifier(pkt.optString("name", "Tech $id")),
                        req1 = r1,
                        req2 = r2,
                        cost = max(1, pkt.optInt("cost", 20))
                    )
                    _state.update { it.copy(rulesetTechs = it.rulesetTechs + (id to info)) }
                }
            }

            FreecivPacketIds.RULESET_GOVERNMENT -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val govName = FreecivStrings.stripIntlQualifier(
                        pkt.optString("name", "").ifBlank { pkt.optString("rule_name", "Government $id") }
                    )
                    _state.update { st ->
                        val updatedPlayers = st.players.mapValues { (_, p) ->
                            if (p.governmentId == id) p.copy(government = govName) else p
                        }
                        st.copy(
                            rulesetGovernments = st.rulesetGovernments + (id to govName),
                            players = updatedPlayers
                        )
                    }
                }
            }

            FreecivPacketIds.RULESET_STYLE -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val name = FreecivStrings.stripIntlQualifier(
                        pkt.optString("name", "").ifBlank { pkt.optString("rule_name", "Style $id") }
                    )
                    val ruleName = FreecivStrings.stripIntlQualifier(pkt.optString("rule_name", name))
                    val info = RulesetStyleInfo(id = id, name = name, ruleName = ruleName)
                    _state.update { it.copy(rulesetStyles = it.rulesetStyles + (id to info)) }
                }
            }

            FreecivPacketIds.RULESET_NATION -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val ruleName = FreecivStrings.stripIntlQualifier(pkt.optString("rule_name", "nation_$id"))
                    val adj = FreecivStrings.stripIntlQualifier(
                        pkt.optString("adjective", "").ifBlank { ruleName }
                    )
                    val plural = FreecivStrings.stripIntlQualifier(
                        pkt.optString("noun_plural", "").ifBlank { adj }
                    )
                    val leaderArr = pkt.optJSONArray("leader_name")
                    val maleArr = pkt.optJSONArray("leader_is_male")
                    val leaders = buildList {
                        if (leaderArr != null) {
                            for (i in 0 until leaderArr.length()) {
                                val lname = FreecivStrings.stripIntlQualifier(leaderArr.optString(i, ""))
                                if (lname.isNotBlank()) {
                                    add(NationLeaderInfo(lname, maleArr?.optBoolean(i, true) ?: true))
                                }
                            }
                        }
                    }
                    val setsArr = pkt.optJSONArray("sets")
                    val setIds = buildSet {
                        if (setsArr != null) {
                            for (i in 0 until setsArr.length()) {
                                add(setsArr.optInt(i, -1))
                            }
                        }
                    }.filter { it >= 0 }.toSet()
                    val isPlayable = pkt.optBoolean("is_playable", true)
                    val barbType = pkt.optInt("barbarian_type", 0)
                    val pickable = pendingNationPickable[id] ?: (isPlayable && barbType == 0)
                    val info = RulesetNationInfo(
                        id = id,
                        ruleName = ruleName,
                        adjective = adj,
                        plural = plural,
                        graphicStr = pkt.optString("graphic_str", ""),
                        styleId = pkt.optInt("style", 0),
                        leaders = leaders,
                        isPlayable = isPlayable,
                        barbarianType = barbType,
                        isPickable = pickable,
                        setIds = setIds
                    )
                    _state.update { st ->
                        val updatedPlayers = st.players.mapValues { (_, p) ->
                            if (p.nationId == id) p.copy(nationName = adj) else p
                        }
                        st.copy(rulesetNations = st.rulesetNations + (id to info), players = updatedPlayers)
                    }
                }
            }

            FreecivPacketIds.NATION_AVAILABILITY -> {
                val arr = pkt.optJSONArray("is_pickable")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        pendingNationPickable[i] = arr.optBoolean(i, false)
                    }
                    _state.update { st ->
                        if (st.rulesetNations.isEmpty()) return@update st
                        val updated = st.rulesetNations.mapValues { (id, info) ->
                            val avail = if (id in 0 until arr.length()) arr.optBoolean(id, info.isPickable) else info.isPickable
                            info.copy(isPickable = avail)
                        }
                        st.copy(rulesetNations = updated)
                    }
                }
            }

            FreecivPacketIds.CITY_NAME_SUGGESTION_INFO -> {
                val unitId = pkt.optInt("unit_id", -1)
                val name = FreecivStrings.stripIntlQualifier(pkt.optString("name", "")).trim()
                if (unitId > 0 && name.isNotBlank()) {
                    _state.update { st ->
                        st.copy(cityNameSuggestions = st.cityNameSuggestions + (unitId to name))
                    }
                }
            }

            FreecivPacketIds.RESEARCH_INFO -> {
                val id = pkt.optInt("id", -1)
                if (id >= 0) {
                    val researching = pkt.optInt("researching", 0)
                    val bulbs = pkt.optInt("bulbs_researched", 0)
                    val cost = max(1, pkt.optInt("researching_cost", 20))
                    val inv = pkt.optString("inventions", "")
                    val known = buildSet {
                        inv.forEachIndexed { idx, ch -> if (ch == '2') add(idx) }
                    }
                    if (known.isNotEmpty()) pendingKnownTechs[id] = known
                    pendingResearch[id] = Triple(researching, bulbs, cost)
                    _state.update { st ->
                        val existing = st.players[id] ?: return@update st
                        val updated = existing.copy(
                            researchTechId = researching,
                            researchBulbs = bulbs,
                            researchCost = cost,
                            knownTechIds = if (known.isNotEmpty()) known else existing.knownTechIds
                        )
                        st.copy(players = st.players + (id to updated))
                    }
                }
            }

            FreecivPacketIds.PLAYER_DIPLSTATE -> {
                val plr1 = pkt.optInt("plr1", -1)
                val plr2 = pkt.optInt("plr2", -1)
                val dtype = pkt.optInt("type", 0)
                if (plr1 >= 0 && plr2 >= 0) {
                    val pact = when (dtype) {
                        1 -> DiplomacyPact.WAR
                        2 -> DiplomacyPact.CEASEFIRE
                        3 -> DiplomacyPact.PEACE
                        4, 6 -> DiplomacyPact.ALLIANCE
                        else -> DiplomacyPact.NEUTRAL
                    }
                    pendingDiplstate.getOrPut(plr1) { mutableMapOf() }[plr2] = pact
                    pendingDiplstate.getOrPut(plr2) { mutableMapOf() }[plr1] = pact
                    _state.update { st ->
                        val updated = st.players.toMutableMap()
                        st.players[plr1]?.let { updated[plr1] = it.copy(diplomacy = it.diplomacy + (plr2 to pact)) }
                        st.players[plr2]?.let { updated[plr2] = it.copy(diplomacy = it.diplomacy + (plr1 to pact)) }
                        st.copy(players = updated)
                    }
                }
            }

            FreecivPacketIds.PLAYER_INFO -> {
                val id = pkt.optInt("playerno", -1)
                if (id >= 0) {
                    val palette = intArrayOf(0xC62828, 0x1565C0, 0x2E7D32, 0xD97706, 0x6A1B9A, 0x00838F)
                    _state.update { st ->
                        val prev = st.players[id]
                        val pr = pendingResearch[id]
                        val known = prev?.knownTechIds?.takeIf { it.isNotEmpty() } ?: pendingKnownTechs[id].orEmpty()
                        val dipl = prev?.diplomacy?.takeIf { it.isNotEmpty() } ?: pendingDiplstate[id]?.toMap().orEmpty()
                        val govId = pkt.optInt("government", -1)
                        val nationId = pkt.optInt("nation", -1)
                        val rawNation = FreecivStrings.stripIntlQualifier(pkt.optString("nation_name", if (nationId < 0) "Random" else "Nation $id"))
                        val resolvedNation = if (nationId < 0) "Random" else (st.rulesetNations[nationId]?.adjective ?: rawNation)
                        val resolvedGov = st.rulesetGovernments[govId] ?: prev?.government ?: "Despotism"
                        val p = ClientPlayer(
                            id = id,
                            name = FreecivStrings.stripIntlQualifier(pkt.optString("name", "Player $id")),
                            nationName = resolvedNation,
                            colorHex = palette[(id and 0x7FFFFFFF) % palette.size],
                            isHuman = pkt.optBoolean("is_human", true),
                            isAlive = pkt.optBoolean("is_alive", true),
                            isReady = pkt.optBoolean("is_ready", false),
                            gold = pkt.optInt("gold", 50),
                            taxRate = pkt.optInt("tax", 30),
                            scienceRate = pkt.optInt("science", 60),
                            luxuryRate = pkt.optInt("luxury", 10),
                            researchTechId = pr?.first ?: pkt.optInt("researching", 0),
                            researchBulbs = pr?.second ?: pkt.optInt("bulbs_researched", 0),
                            researchCost = max(1, pr?.third ?: pkt.optInt("researching_cost", 20)),
                            knownTechIds = known,
                            score = pkt.optInt("score", 0),
                            government = resolvedGov,
                            diplomacy = dipl,
                            governmentId = govId,
                            nationId = nationId,
                            isBarbarian = pkt.optInt("barbarian_type", 0) != 0,
                            styleId = pkt.optInt("style", 0)
                        )
                        st.copy(players = st.players + (id to p))
                    }
                }
            }

            FreecivPacketIds.CITY_INFO, FreecivPacketIds.CITY_SHORT_INFO -> {
                val id = pkt.optInt("id", -1)
                val tileIdx = pkt.optInt("tile", 0)
                val isShortInfo = pid == FreecivPacketIds.CITY_SHORT_INFO
                if (id >= 0) {
                    _state.update { st ->
                        val w = max(1, st.mapWidth)
                        val prev = st.cities[id]
                        val buildings = if (pkt.has("improvements")) parseBitVectorIndices(pkt, "improvements") else (prev?.buildings ?: emptySet())
                        val prodIsUnit = pkt.optInt("production_kind", 1) == 1
                        val prodKind = pkt.optInt("production_value", 0)
                        val prodName = FreecivStrings.stripIntlQualifier(pkt.optString("production_name", "")).ifBlank {
                            if (prodIsUnit) st.rulesetUnits[prodKind]?.name ?: "Unit #$prodKind"
                            else st.rulesetBuildings[prodKind]?.name ?: "Building #$prodKind"
                        }
                        val cityName = FreecivStrings.stripIntlQualifier(pkt.optString("name", prev?.name ?: "City $id"))
                        val city = if (isShortInfo && prev != null) {
                            prev.copy(
                                name = cityName,
                                ownerId = pkt.optInt("owner", prev.ownerId),
                                x = tileIdx % w,
                                y = tileIdx / w,
                                size = pkt.optInt("size", prev.size),
                                buildings = buildings
                            )
                        } else {
                            ClientCity(
                                id = id,
                                name = cityName,
                                ownerId = pkt.optInt("owner", 0),
                                x = tileIdx % w,
                                y = tileIdx / w,
                                size = pkt.optInt("size", 1),
                                foodStock = pkt.optInt("food_stock", 0),
                                foodNeed = max(1, pkt.optInt("granary_size", 20)),
                                shieldStock = pkt.optInt("shield_stock", 0),
                                prodCost = max(1, pkt.optInt("production_cost", 20)),
                                prodName = prodName,
                                prodIsUnit = prodIsUnit,
                                prodKindId = prodKind,
                                surplusFood = pkt.optInt("surplus_food", 2),
                                surplusShields = pkt.optInt("surplus_shields", 2),
                                tradeTotal = pkt.optInt("trade", 3),
                                goldPerTurn = pkt.optInt("prod_gold", 1),
                                sciencePerTurn = pkt.optInt("prod_science", 2),
                                luxuryPerTurn = pkt.optInt("prod_luxury", 0),
                                happyCitizens = pkt.optInt("ppl_happy", 1),
                                contentCitizens = pkt.optInt("ppl_content", 1),
                                unhappyCitizens = pkt.optInt("ppl_unhappy", 0),
                                buildings = buildings,
                                workedOffsets = prev?.workedOffsets ?: emptySet(),
                                isShortInfo = isShortInfo
                            )
                        }
                        val updatedTiles = st.tiles.toMutableList()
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
                        st.copy(cities = st.cities + (id to city), tiles = updatedTiles)
                    }
                }
            }

            FreecivPacketIds.CITY_REMOVE -> {
                val cityId = pkt.optInt("city_id", -1)
                if (cityId >= 0) {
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
            }

            FreecivPacketIds.UNIT_INFO -> {
                val id = pkt.optInt("id", -1)
                val tileIdx = pkt.optInt("tile", 0)
                if (id >= 0) {
                    _state.update { st ->
                        val w = max(1, st.mapWidth)
                        val typeId = pkt.optInt("type", 0)
                        val rUnit = st.rulesetUnits[typeId]
                        val name = rUnit?.name ?: FreecivStrings.stripIntlQualifier(pkt.optString("type_name", "Warriors"))
                        val rawAct = pkt.optInt("activity", 0)
                        val ssa = pkt.optInt("ssa_controller", 0)
                        val effAct = if (rawAct == FreecivActivityCodes.IDLE) {
                            when (ssa) {
                                FreecivSsaAgents.AUTOEXPLORE -> FreecivActivityCodes.EXPLORE
                                FreecivSsaAgents.AUTOSETTLER -> 16
                                else -> rawAct
                            }
                        } else rawAct
                        val unit = ClientUnit(
                            id = id,
                            ownerId = pkt.optInt("owner", 0),
                            typeId = typeId,
                            typeName = name,
                            visualId = rUnit?.visualId ?: VoxelUnitId.fromFreecivRuleName(name),
                            x = tileIdx % w,
                            y = tileIdx / w,
                            hp = pkt.optInt("hp", rUnit?.hp ?: 10),
                            maxHp = rUnit?.hp ?: 10,
                            movesLeft = pkt.optInt("movesleft", rUnit?.moveRate ?: 3),
                            maxMoves = rUnit?.moveRate ?: 3,
                            veteran = pkt.optInt("veteran", 0),
                            homeCityId = pkt.optInt("homecity", 0),
                            order = UnitOrderType.fromFreecivActivity(effAct)
                        )
                        st.copy(units = st.units + (id to unit))
                    }
                }
            }

            FreecivPacketIds.UNIT_REMOVE -> {
                val unitId = pkt.optInt("unit_id", -1)
                if (unitId >= 0) {
                    _state.update {
                        it.copy(
                            units = it.units - unitId,
                            cityNameSuggestions = it.cityNameSuggestions - unitId
                        )
                    }
                }
            }

            FreecivPacketIds.CHAT_MSG -> {
                val text = pkt.optString("message", "")
                if (text.isNotBlank()) {
                    _state.update { st ->
                        val w = max(1, st.mapWidth)
                        val tileIdx = pkt.optInt("tile", -1)
                        val coords = if (tileIdx >= 0 && st.mapWidth > 0) (tileIdx % w) to (tileIdx / w) else null
                        val nextMsgs = (st.messages + GameMessage(msgSeq++, st.turn, text, coords?.first, coords?.second)).takeLast(120)
                        st.copy(messages = nextMsgs)
                    }
                }
            }

            FreecivPacketIds.BEGIN_TURN -> {
                _state.update { it.copy(connectionPhase = ConnectionPhase.RUNNING, turnDoneSent = false) }
            }
        }
    }

    private fun parseBitVectorIndices(obj: JSONObject, key: String): Set<Int> {
        val raw = obj.opt(key) ?: return emptySet()
        return when (raw) {
            is String -> buildSet {
                raw.forEachIndexed { idx, ch -> if (ch == '1' || ch == '2') add(idx) }
            }
            is JSONArray -> buildSet {
                for (i in 0 until raw.length()) {
                    val v = raw.opt(i)
                    if (v == true || v == 1) add(i)
                }
            }
            else -> emptySet()
        }
    }

    private fun hasBitSet(obj: JSONObject, key: String, index: Int): Boolean {
        val raw = obj.opt(key) ?: return false
        return when (raw) {
            is String -> index in raw.indices && (raw[index] == '1' || raw[index] == '2')
            is JSONArray -> index in 0 until raw.length() && (raw.opt(index) == true || raw.optInt(index, 0) != 0)
            else -> false
        }
    }

    private fun parseReqs(arr: JSONArray?): List<BuildRequirement> {
        if (arr == null || arr.length() == 0) return emptyList()
        val list = ArrayList<BuildRequirement>(arr.length())
        for (i in 0 until arr.length()) {
            val req = arr.optJSONObject(i) ?: continue
            val kind = when {
                req.has("kind") -> req.optInt("kind", FreecivReqKinds.NONE)
                req.has("type") -> req.optInt("type", FreecivReqKinds.NONE)
                else -> FreecivReqKinds.NONE
            }
            val value = req.optInt("value", 0)
            val range = req.optInt("range", FreecivReqRanges.LOCAL)
            val present = req.optBoolean("present", true)
            if (kind != FreecivReqKinds.NONE) {
                list.add(BuildRequirement(kind = kind, value = value, range = range, present = present))
            }
        }
        return list
    }

    private companion object {
        const val UCF_BUILD_ANYWHERE = 4
        const val UTYF_UNIQUE = 16
        const val UTYF_NOBUILD = 22
        const val UTYF_BARBARIAN_ONLY = 25
        const val EFFECT_ENABLE_NUKE = 4
        const val EFFECT_ENABLE_SPACE = 5
        const val EFFECT_SS_STRUCTURAL = 32
        const val EFFECT_SS_COMPONENT = 33
        const val EFFECT_SS_MODULE = 34
    }
}
