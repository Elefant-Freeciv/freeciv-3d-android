package com.example.freeciv.net

import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.DiplomacyPact
import com.example.freeciv.model.ProtocolType
import com.example.voxel.VoxelTileId
import kotlinx.coroutines.flow.StateFlow

interface FreecivTransport {
    val protocol: ProtocolType
    val state: StateFlow<ClientGameState>

    suspend fun connect(host: String, port: Int, playerName: String, wsPath: String = "/civsocket")
    fun disconnect()

    // Lobby / Chat / Console commands
    fun sendChatOrCommand(text: String)
    fun setPlayerReady(ready: Boolean)
    fun selectNation(playerNo: Int, nationId: Int, leaderName: String, isMale: Boolean, styleId: Int)

    // Unit orders & actions
    fun moveUnitStep(unitId: Int, targetX: Int, targetY: Int)
    fun unitFoundCity(unitId: Int, cityName: String)
    fun requestCityNameSuggestion(unitId: Int)
    fun unitDoAction(unitId: Int, actionId: Int, targetX: Int, targetY: Int, subTargetId: Int = -1, name: String = "")
    fun unitDoActionOnTarget(unitId: Int, targetId: Int, actionId: Int, subTargetId: Int = -1, name: String = "")
    fun unitSetActivity(unitId: Int, activityCode: Int, targetExtra: Int = -1)
    fun unitSetSsa(unitId: Int, ssaCode: Int)
    fun unitDisband(unitId: Int, recover: Boolean = false)

    // City management
    fun cityChangeProduction(cityId: Int, isUnit: Boolean, kindId: Int)
    fun cityBuyProduction(cityId: Int)
    fun cityToggleWorker(cityId: Int, offsetX: Int, offsetY: Int, assign: Boolean)
    fun cityRename(cityId: Int, newName: String)

    // Empire / Research / Diplomacy / Turn
    fun setResearchTech(techId: Int)
    fun setTaxRates(tax: Int, science: Int, luxury: Int)
    fun sendDiplomacyAction(targetPlayerId: Int, pact: DiplomacyPact)
    fun sendTurnDone()
}

object FreecivStrings {
    fun stripIntlQualifier(text: String): String {
        if (!text.startsWith("?")) return text
        val colon = text.indexOf(':')
        return if (colon > 0 && colon + 1 < text.length) text.substring(colon + 1) else text
    }
}

object TerrainMapper {
    fun mapTerrainNameToVoxel(name: String, hasCity: Boolean = false, citySize: Int = 0, hasIrrigation: Boolean = false, hasFarmland: Boolean = false): VoxelTileId {
        val n = name.lowercase()
        val base = when {
            "deep" in n || "ocean" in n && "coast" !in n -> VoxelTileId.OCEAN
            "coast" in n || "shallow" in n -> VoxelTileId.COAST
            "lake" in n -> VoxelTileId.LAKE
            "forest" in n -> VoxelTileId.FOREST
            "jungle" in n -> VoxelTileId.JUNGLE
            "hill" in n -> VoxelTileId.HILLS
            "mountain" in n -> VoxelTileId.MOUNTAINS
            "desert" in n -> VoxelTileId.DESERT
            "swamp" in n || "marsh" in n -> VoxelTileId.SWAMP
            "tundra" in n -> VoxelTileId.TUNDRA
            "glacier" in n || "arctic" in n || "ice" in n -> VoxelTileId.ICE
            "plain" in n -> VoxelTileId.PLAINS
            "grass" in n || "meadow" in n -> VoxelTileId.MEADOW
            else -> VoxelTileId.MEADOW
        }
        if (!hasCity && (base == VoxelTileId.MEADOW || base == VoxelTileId.PLAINS)) {
            if (hasFarmland) return VoxelTileId.REDBARN
            if (hasIrrigation) return VoxelTileId.HOMESTEAD
        }
        return base
    }
}

object FreecivPacketIds {
    // Official Freeciv 3.2 / Freeciv-web core packet IDs (packets.def)
    const val SERVER_JOIN_REQ = 4
    const val SERVER_JOIN_REPLY = 5
    const val CHAT_MSG_REQ = 26
    const val CHAT_MSG = 25
    const val CITY_BUY = 34
    const val CITY_CHANGE = 35
    const val CITY_WORKLIST = 36
    const val CITY_MAKE_SPECIALIST = 37
    const val CITY_MAKE_WORKER = 38
    const val CITY_RENAME = 40
    const val CITY_REMOVE = 30
    const val CITY_INFO = 31
    const val CITY_SHORT_INFO = 32
    const val PLAYER_PHASE_DONE = 52
    const val PLAYER_RATES = 53
    const val PLAYER_RESEARCH = 55
    const val PLAYER_INFO = 51
    const val PLAYER_DIPLSTATE = 59
    const val RESEARCH_INFO = 60
    const val UNIT_REMOVE = 62
    const val UNIT_INFO = 63
    const val UNIT_SHORT_INFO = 64
    const val UNIT_SERVER_SIDE_AGENT_SET = 74
    const val UNIT_DO_ACTION = 84
    const val UNIT_ORDERS = 73
    const val UNIT_CHANGE_ACTIVITY = 222
    const val MAP_INFO = 17
    const val TILE_INFO = 15
    const val GAME_INFO = 16
    const val NEW_YEAR = 127
    const val BEGIN_TURN = 128
    const val END_TURN = 129
    const val RULESET_UNIT = 140
    const val RULESET_TECH = 144
    const val RULESET_BUILDING = 150
    const val RULESET_TERRAIN = 151
    const val RULESET_UNIT_CLASS = 152
    const val RULESET_EFFECT = 175
    const val RULESET_UNIT_FLAG = 229
    const val RULESET_TERRAIN_FLAG = 231
    const val RULESET_EXTRA = 232
    const val RULESET_ACTION_ENABLER = 235
    const val CONN_INFO = 115
    const val NATION_SELECT_REQ = 10
    const val PLAYER_READY = 11
    const val CITY_NAME_SUGGESTION_REQ = 43
    const val CITY_NAME_SUGGESTION_INFO = 44
    const val RULESET_GOVERNMENT = 145
    const val RULESET_NATION = 148
    const val NATION_AVAILABILITY = 237
    const val RULESET_STYLE = 239
    const val DIPLOMACY_INIT_MEETING_REQ = 95
    const val DIPLOMACY_CREATE_CLAUSE_REQ = 98
    const val DIPLOMACY_ACCEPT_TREATY_REQ = 102
    const val DIPLOMACY_CANCEL_PACT = 105
}

/**
 * Exact `enum unit_activity` codes from `common/fc_types.h`.
 */
object FreecivActivityCodes {
    const val IDLE = 0
    const val CULTIVATE = 1
    const val MINE = 2
    const val IRRIGATE = 3
    const val FORTIFIED = 4
    const val SENTRY = 5
    const val PILLAGE = 6
    const val GOTO = 7
    const val EXPLORE = 8
    const val TRANSFORM = 9
    const val FORTIFYING = 10
    const val CLEAN = 11
    const val BASE = 12
    const val GEN_ROAD = 13
    const val CONVERT = 14
    const val PLANT = 15
}

/**
 * Exact `enum server_side_agent` codes from `common/unit.h`.
 */
object FreecivSsaAgents {
    const val NONE = 0
    const val AUTOSETTLER = 1
    const val AUTOEXPLORE = 2
}

/**
 * Exact `enum gen_action` IDs from `common/actions.h` (Freeciv 3.2.7).
 */
object FreecivActionIds {
    const val ESTABLISH_EMBASSY = 0
    const val SPY_INVESTIGATE_CITY = 2
    const val SPY_POISON = 4
    const val SPY_STEAL_GOLD = 6
    const val SPY_SABOTAGE_CITY = 8
    const val SPY_TARGETED_SABOTAGE_CITY = 10
    const val SPY_SABOTAGE_CITY_PRODUCTION = 12
    const val SPY_STEAL_TECH = 14
    const val SPY_TARGETED_STEAL_TECH = 16
    const val SPY_INCITE_CITY = 18
    const val TRADE_ROUTE = 20
    const val MARKETPLACE = 21
    const val HELP_WONDER = 22
    const val SPY_BRIBE_UNIT = 23
    const val CAPTURE_UNITS = 24
    const val SPY_SABOTAGE_UNIT = 25
    const val FOUND_CITY = 27
    const val JOIN_CITY = 28
    const val NUKE = 33
    const val NUKE_CITY = 34
    const val NUKE_UNITS = 35
    const val DISBAND_UNIT_RECOVER = 38
    const val DISBAND_UNIT = 39
    const val HOME_CITY = 40
    const val UPGRADE_UNIT = 42
    const val CONVERT = 43
    const val AIRLIFT = 44
    const val ATTACK = 45
    const val CONQUER_CITY = 51
    const val BOMBARD = 55
    const val FORTIFY = 61
    const val CULTIVATE = 62
    const val PLANT = 63
    const val TRANSFORM_TERRAIN = 64
    const val ROAD = 65
    const val IRRIGATE = 66
    const val MINE = 67
    const val BASE = 68
    const val PILLAGE = 69
    const val TRANSPORT_BOARD = 70
    const val TRANSPORT_DEBOARD = 73
    const val TRANSPORT_EMBARK = 74
    const val TRANSPORT_DISEMBARK1 = 78
    const val TRANSPORT_LOAD = 82
    const val TRANSPORT_UNLOAD = 85
    const val SPY_ATTACK = 87
    const val HEAL_UNIT = 100
    const val PARADROP = 102
    const val CLEAN = 119

    // Special client-side sub-target sentinels resolved by JNI / client ruleset cache
    const val SUB_TARGET_NONE = -1
    const val SUB_TARGET_AIRBASE = -2
    const val SUB_TARGET_FORTRESS = -3
}
