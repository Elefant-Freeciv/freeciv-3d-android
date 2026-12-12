package com.example.freeciv.model

import com.example.voxel.TileVisibility
import com.example.voxel.VoxelExtraId
import com.example.voxel.VoxelTileId
import com.example.voxel.VoxelUnitId

enum class ProtocolType(val label: String) {
    STANDARD_TCP_3_2("Freeciv 3.2.x TCP"),
    FREECIV_WEB_WS("Freeciv-Web WebSocket")
}

enum class ConnectionPhase {
    DISCONNECTED,
    STARTING_LOCAL_SERVER,
    CONNECTING,
    PREGAME_LOBBY,
    RUNNING,
    ERROR
}

enum class DiplomacyPact {
    WAR, NEUTRAL, CEASEFIRE, PEACE, ALLIANCE
}

enum class UnitOrderType(val label: String) {
    IDLE("Ready"),
    CULTIVATE("Cultivating"),
    MINE("Mining"),
    IRRIGATION("Irrigating"),
    FORTIFIED("Fortified"),
    FORTIFYING("Fortifying"),
    SENTRY("Sentry"),
    PILLAGE("Pillaging"),
    GOTO("Go To"),
    EXPLORE("Exploring"),
    AUTO_WORKER("Auto-Worker"),
    TRANSFORM("Transforming"),
    CLEAN("Cleaning"),
    BASE("Building Base"),
    ROAD("Building Road"),
    CONVERT("Converting"),
    PLANT("Planting Forest");

    companion object {
        fun fromFreecivActivity(activity: Int): UnitOrderType = when (activity) {
            1 -> CULTIVATE
            2 -> MINE
            3 -> IRRIGATION
            4 -> FORTIFIED
            5 -> SENTRY
            6 -> PILLAGE
            7 -> GOTO
            8 -> EXPLORE
            9 -> TRANSFORM
            10 -> FORTIFYING
            11 -> CLEAN
            12 -> BASE
            13 -> ROAD
            14 -> CONVERT
            15 -> PLANT
            16 -> AUTO_WORKER
            else -> IDLE
        }
    }
}

object FreecivReqKinds {
    const val NONE = 0
    const val ADVANCE = 1
    const val GOVERNMENT = 2
    const val IMPROVEMENT = 3
    const val TERRAIN = 4
    const val NATION = 5
    const val UTYPE = 6
    const val UTFLAG = 7
    const val UCLASS = 8
    const val UCFLAG = 9
    const val MINSIZE = 12
    const val AI_LEVEL = 13
    const val TERRAINCLASS = 14
    const val MINYEAR = 15
    const val TERRFLAG = 19
    const val EXTRA = 22
    const val TECHFLAG = 23
    const val IMPR_GENUS = 36
    const val MINTECHS = 38
    const val IMPR_FLAG = 53
    const val SITE = 58
}

object FreecivReqRanges {
    const val LOCAL = 0
    const val TILE = 1
    const val CADJACENT = 2
    const val ADJACENT = 3
    const val CITY = 4
    const val TRADE_ROUTE = 5
    const val CONTINENT = 6
    const val PLAYER = 7
    const val TEAM = 8
    const val ALLIANCE = 9
    const val WORLD = 10
}

object FreecivTerrainClass {
    const val LAND = 0
    const val OCEAN = 1
}

object FreecivBuildingGenus {
    const val GREAT_WONDER = 0
    const val SMALL_WONDER = 1
    const val IMPROVEMENT = 2
    const val SPECIAL = 3
    const val CONVERT = 4
}

data class BuildRequirement(
    val kind: Int,
    val value: Int,
    val range: Int,
    val present: Boolean = true
)

data class RulesetUnitClassInfo(
    val id: Int,
    val name: String,
    val buildAnywhere: Boolean = true
)

data class RulesetTerrainInfo(
    val id: Int,
    val name: String,
    val food: Int,
    val shield: Int,
    val trade: Int,
    val moveCost: Int,
    val defenseBonus: Int,
    val tclass: Int = FreecivTerrainClass.LAND,
    val nativeUnitClasses: Set<Int> = emptySet(),
    val terrainFlagIds: Set<Int> = emptySet()
)

data class RulesetUnitInfo(
    val id: Int,
    val name: String,
    val visualId: VoxelUnitId,
    val buildCost: Int,
    val attack: Int,
    val defense: Int,
    val hp: Int,
    val moveRate: Int,
    val techReqId: Int = -1,
    val obsoletedById: Int = -1,
    val unitClassId: Int = -1,
    val noBuild: Boolean = false,
    val barbarianOnly: Boolean = false,
    val uniqueUnit: Boolean = false,
    val requiresNukeEnabled: Boolean = false,
    val canFoundCity: Boolean = false,
    val buildReqs: List<BuildRequirement> = emptyList()
)

data class RulesetBuildingInfo(
    val id: Int,
    val name: String,
    val buildCost: Int,
    val upkeep: Int,
    val isWonder: Boolean = false,
    val techReqId: Int = -1,
    val helpText: String = "",
    val genus: Int = FreecivBuildingGenus.IMPROVEMENT,
    val isSpacePart: Boolean = false,
    val reqs: List<BuildRequirement> = emptyList(),
    val obsReqs: List<BuildRequirement> = emptyList()
)

data class RulesetTechInfo(
    val id: Int,
    val name: String,
    val req1: Int = -1,
    val req2: Int = -1,
    val cost: Int = 20,
    val era: String = "Ancient"
)

data class NationLeaderInfo(
    val name: String,
    val isMale: Boolean = true
)

data class RulesetNationInfo(
    val id: Int,
    val ruleName: String,
    val adjective: String,
    val plural: String,
    val graphicStr: String = "",
    val styleId: Int = 0,
    val leaders: List<NationLeaderInfo> = emptyList(),
    val isPlayable: Boolean = true,
    val barbarianType: Int = 0,
    val isPickable: Boolean = true,
    val setIds: Set<Int> = emptySet()
)

data class RulesetStyleInfo(
    val id: Int,
    val name: String,
    val ruleName: String
)

data class MapTileState(
    val x: Int,
    val y: Int,
    val terrainId: Int,
    val terrainName: String,
    val visualTile: VoxelTileId,
    val extras: Set<VoxelExtraId> = emptySet(),
    val ownerPlayerId: Int? = null,
    val cityId: Int? = null,
    val visibility: TileVisibility = TileVisibility.UNEXPLORED,
    val foodYield: Int = 1,
    val shieldYield: Int = 1,
    val tradeYield: Int = 1,
    val rawExtraIds: Set<Int> = emptySet()
)

data class ClientUnit(
    val id: Int,
    val ownerId: Int,
    val typeId: Int,
    val typeName: String,
    val visualId: VoxelUnitId,
    val x: Int,
    val y: Int,
    val hp: Int,
    val maxHp: Int,
    val movesLeft: Int,
    val maxMoves: Int,
    val veteran: Int = 0,
    val homeCityId: Int = 0,
    val order: UnitOrderType = UnitOrderType.IDLE,
    val activityProgress: Int = 0
) {
    /**
     * Fortified, sentried, automated, or otherwise busy units count as having 0 movement points
     * for unit auto-selection and "Next Unit" cycling, while still preserving their actual
     * server `movesLeft` for display and manual inspection.
     */
    val effectiveMovesLeft: Int
        get() = if (order == UnitOrderType.IDLE && movesLeft > 0) movesLeft else 0

    val isSelectableForAutoAdvance: Boolean
        get() = effectiveMovesLeft > 0
}

data class ClientCity(
    val id: Int,
    val name: String,
    val ownerId: Int,
    val x: Int,
    val y: Int,
    val size: Int,
    val foodStock: Int,
    val foodNeed: Int,
    val shieldStock: Int,
    val prodCost: Int,
    val prodName: String,
    val prodIsUnit: Boolean,
    val prodKindId: Int,
    val surplusFood: Int,
    val surplusShields: Int,
    val tradeTotal: Int,
    val goldPerTurn: Int,
    val sciencePerTurn: Int,
    val luxuryPerTurn: Int,
    val happyCitizens: Int,
    val contentCitizens: Int,
    val unhappyCitizens: Int,
    val buildings: Set<Int> = emptySet(),
    val workedOffsets: Set<Pair<Int, Int>> = emptySet(),
    val isShortInfo: Boolean = false
) {
    fun turnsToBuild(): Int? {
        val remaining = kotlin.math.max(0, prodCost - shieldStock)
        if (remaining == 0) return 0
        if (surplusShields <= 0) return null
        return kotlin.math.ceil(remaining.toFloat() / surplusShields.toFloat()).toInt()
    }

    fun turnsToGrow(): Int? {
        if (surplusFood <= 0) return null
        val remaining = kotlin.math.max(0, foodNeed - foodStock)
        return kotlin.math.max(1, kotlin.math.ceil(remaining.toFloat() / surplusFood.toFloat()).toInt())
    }

    fun isInDisorder(): Boolean = unhappyCitizens > happyCitizens
}

data class ClientPlayer(
    val id: Int,
    val name: String,
    val nationName: String,
    val colorHex: Int,
    val isHuman: Boolean,
    val isAlive: Boolean = true,
    val isReady: Boolean = false,
    val gold: Int = 50,
    val taxRate: Int = 30,
    val scienceRate: Int = 60,
    val luxuryRate: Int = 10,
    val researchTechId: Int = 0,
    val researchBulbs: Int = 0,
    val researchCost: Int = 20,
    val knownTechIds: Set<Int> = emptySet(),
    val score: Int = 0,
    val government: String = "Despotism",
    val diplomacy: Map<Int, DiplomacyPact> = emptyMap(),
    val governmentId: Int = -1,
    val nationId: Int = -1,
    val isBarbarian: Boolean = false,
    val styleId: Int = 0
)

data class GameMessage(
    val id: Long,
    val turn: Int,
    val text: String,
    val x: Int? = null,
    val y: Int? = null,
    val isUrgent: Boolean = false
)

data class MetaserverEntry(
    val host: String,
    val port: Int,
    val version: String,
    val state: String,
    val players: String,
    val message: String,
    val protocol: ProtocolType
)

data class ClientGameState(
    val connectionPhase: ConnectionPhase = ConnectionPhase.DISCONNECTED,
    val statusBanner: String = "Ready",
    val activeProtocol: ProtocolType = ProtocolType.STANDARD_TCP_3_2,
    val connectedHost: String = "",
    val connectedPort: Int = 5556,
    val isEmbeddedServerRunning: Boolean = false,
    val serverLogLines: List<String> = emptyList(),
    val turn: Int = 1,
    val year: Int = -4000,
    val myPlayerId: Int = -1,
    val mapWidth: Int = 0,
    val mapHeight: Int = 0,
    val topologyId: Int = 0,
    val wrapId: Int = 1,
    val tiles: List<MapTileState> = emptyList(),
    val players: Map<Int, ClientPlayer> = emptyMap(),
    val units: Map<Int, ClientUnit> = emptyMap(),
    val cities: Map<Int, ClientCity> = emptyMap(),
    val rulesetTerrains: Map<Int, RulesetTerrainInfo> = emptyMap(),
    val rulesetUnits: Map<Int, RulesetUnitInfo> = emptyMap(),
    val rulesetBuildings: Map<Int, RulesetBuildingInfo> = emptyMap(),
    val rulesetTechs: Map<Int, RulesetTechInfo> = emptyMap(),
    val messages: List<GameMessage> = emptyList(),
    val turnDoneSent: Boolean = false,
    val rulesetUnitClasses: Map<Int, RulesetUnitClassInfo> = emptyMap(),
    val rulesetExtraNames: Map<Int, String> = emptyMap(),
    val rulesetTerrainFlagNames: Map<Int, String> = emptyMap(),
    val greatWonderOwners: Map<Int, Int> = emptyMap(),
    val nukeEnablingBuildingIds: Set<Int> = emptySet(),
    val spaceEnablingBuildingIds: Set<Int> = emptySet(),
    val globalKnownTechIds: Set<Int> = emptySet(),
    val rulesetGovernments: Map<Int, String> = emptyMap(),
    val rulesetNations: Map<Int, RulesetNationInfo> = emptyMap(),
    val rulesetStyles: Map<Int, RulesetStyleInfo> = emptyMap(),
    val cityNameSuggestions: Map<Int, String> = emptyMap(),
    val cityMinDist: Int = 2
) {
    val myPlayer: ClientPlayer? get() = players[myPlayerId]
}
