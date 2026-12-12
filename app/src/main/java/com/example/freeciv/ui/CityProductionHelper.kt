package com.example.freeciv.ui

import com.example.freeciv.model.BuildRequirement
import com.example.freeciv.model.ClientCity
import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.ClientPlayer
import com.example.freeciv.model.FreecivBuildingGenus
import com.example.freeciv.model.FreecivReqKinds
import com.example.freeciv.model.FreecivReqRanges
import com.example.freeciv.model.FreecivTerrainClass
import com.example.freeciv.model.MapTileState
import com.example.freeciv.model.MapTopology
import com.example.freeciv.model.RulesetBuildingInfo
import com.example.freeciv.model.RulesetUnitInfo
import com.example.voxel.VoxelExtraId

/**
 * Evaluates Freeciv buildability rules for units and buildings/wonders in a city,
 * matching Freeciv 3.2.x `can_city_build_unit_now()` and `can_city_build_improvement_now()`.
 */
object CityProductionHelper {

    fun filterBuildableUnits(city: ClientCity, game: ClientGameState): List<RulesetUnitInfo> =
        game.rulesetUnits.values
            .filter { canCityBuildUnit(city, it, game) }
            .sortedWith(compareBy<RulesetUnitInfo> { it.buildCost }.thenBy { it.id })

    fun filterBuildableBuildings(city: ClientCity, game: ClientGameState): List<RulesetBuildingInfo> =
        game.rulesetBuildings.values
            .filter { canCityBuildBuilding(city, it, game) }
            .sortedWith(compareBy<RulesetBuildingInfo> { it.buildCost }.thenBy { it.id })

    fun canCityBuildUnit(city: ClientCity, unit: RulesetUnitInfo, game: ClientGameState): Boolean {
        val player = game.players[city.ownerId]
        if (!canPlayerBuildUnitDirect(player, unit, considerImprReqs = false, game = game)) {
            return false
        }

        // City- and tile-scoped build requirements
        if (unit.buildReqs.isNotEmpty()) {
            for (req in unit.buildReqs) {
                if (req.range < FreecivReqRanges.PLAYER && !isReqActive(req, city, player, game)) {
                    return false
                }
            }
        }

        // Coastal / native terrain requirement for units without UCF_BUILD_ANYWHERE (e.g., ships)
        val unitClass = game.rulesetUnitClasses[unit.unitClassId]
        if (unitClass != null && !unitClass.buildAnywhere && hasMapTiles(game)) {
            val nearby = tilesInRange(city, FreecivReqRanges.ADJACENT, game)
            val hasNativeTile = nearby.any { tile ->
                val rTer = game.rulesetTerrains[tile.terrainId]
                if (rTer != null && rTer.nativeUnitClasses.isNotEmpty()) {
                    unit.unitClassId in rTer.nativeUnitClasses
                } else {
                    inferTerrainClass(tile, game) == FreecivTerrainClass.OCEAN
                }
            }
            if (!hasNativeTile) return false
        }

        // Obsoletion chain (cannot build a unit if player can directly build its upgrade)
        var obsId = unit.obsoletedById
        val visited = HashSet<Int>()
        while (obsId >= 0 && visited.add(obsId) && visited.size <= 32) {
            val obsUnit = game.rulesetUnits[obsId] ?: break
            if (canPlayerBuildUnitDirect(player, obsUnit, considerImprReqs = true, game = game)) {
                return false
            }
            obsId = obsUnit.obsoletedById
        }

        return true
    }

    fun canCityBuildBuilding(
        city: ClientCity,
        building: RulesetBuildingInfo,
        game: ClientGameState
    ): Boolean {
        if (building.id in city.buildings) {
            return false
        }
        val player = game.players[city.ownerId]
        if (!canPlayerBuildBuildingDirect(player, building, game)) {
            return false
        }

        if (building.reqs.isNotEmpty()) {
            for (req in building.reqs) {
                if (!isReqActive(req, city, player, game)) {
                    return false
                }
            }
        } else if (building.techReqId > 0 && player != null) {
            if (building.techReqId !in player.knownTechIds) {
                return false
            }
        }

        // Improvement is obsolete if ANY obsolete_by requirement is currently active
        for (obsReq in building.obsReqs) {
            if (isReqActive(obsReq, city, player, game)) {
                return false
            }
        }

        return true
    }

    private fun canPlayerBuildUnitDirect(
        player: ClientPlayer?,
        unit: RulesetUnitInfo,
        considerImprReqs: Boolean,
        game: ClientGameState
    ): Boolean {
        if (unit.noBuild) return false
        if (unit.barbarianOnly && player?.isBarbarian != true) return false
        if (unit.uniqueUnit && player != null &&
            game.units.values.any { it.ownerId == player.id && it.typeId == unit.id }
        ) {
            return false
        }
        if (unit.requiresNukeEnabled && !isNukeEnabled(game)) {
            return false
        }

        if (unit.buildReqs.isNotEmpty()) {
            for (req in unit.buildReqs) {
                if (req.kind == FreecivReqKinds.IMPROVEMENT &&
                    req.range == FreecivReqRanges.CITY &&
                    req.present
                ) {
                    val reqBldg = game.rulesetBuildings[req.value]
                    if (reqBldg != null && reqBldg.genus == FreecivBuildingGenus.GREAT_WONDER) {
                        val owner = game.greatWonderOwners[reqBldg.id]
                        if (owner != null && owner != player?.id) {
                            return false
                        }
                    } else if (considerImprReqs && reqBldg != null) {
                        val ownedSmallWonder = reqBldg.genus == FreecivBuildingGenus.SMALL_WONDER &&
                            player != null &&
                            game.cities.values.any { it.ownerId == player.id && reqBldg.id in it.buildings }
                        if (!ownedSmallWonder && !canPlayerBuildBuildingDirect(player, reqBldg, game)) {
                            return false
                        }
                    }
                }
                if (req.range >= FreecivReqRanges.PLAYER && !isReqActive(req, null, player, game)) {
                    return false
                }
            }
        } else if (unit.techReqId > 0 && player != null) {
            if (unit.techReqId !in player.knownTechIds) {
                return false
            }
        }

        return true
    }

    private fun canPlayerBuildBuildingDirect(
        player: ClientPlayer?,
        building: RulesetBuildingInfo,
        game: ClientGameState
    ): Boolean {
        if (building.genus == FreecivBuildingGenus.GREAT_WONDER) {
            if (building.id in game.greatWonderOwners) {
                return false
            }
        }
        if (building.genus == FreecivBuildingGenus.SMALL_WONDER && player != null) {
            if (game.cities.values.any { it.ownerId == player.id && building.id in it.buildings }) {
                return false
            }
        }
        if (building.isSpacePart && !isSpaceEnabled(game)) {
            return false
        }

        if (building.reqs.isNotEmpty()) {
            for (req in building.reqs) {
                if (req.range >= FreecivReqRanges.PLAYER && !isReqActive(req, null, player, game)) {
                    return false
                }
            }
        } else if (building.techReqId > 0 && player != null) {
            if (building.techReqId !in player.knownTechIds) {
                return false
            }
        }
        return true
    }

    private fun isNukeEnabled(game: ClientGameState): Boolean {
        if (game.nukeEnablingBuildingIds.isEmpty()) return true
        return game.nukeEnablingBuildingIds.any { isBuildingPresentAnywhereIncludingSurviving(it, game) }
    }

    private fun isSpaceEnabled(game: ClientGameState): Boolean {
        if (game.spaceEnablingBuildingIds.isEmpty()) return true
        return game.spaceEnablingBuildingIds.any { isBuildingPresentAnywhereIncludingSurviving(it, game) }
    }

    private fun isBuildingPresentAnywhereIncludingSurviving(buildingId: Int, game: ClientGameState): Boolean {
        if (buildingId in game.greatWonderOwners) return true
        return game.cities.values.any { buildingId in it.buildings }
    }

    internal fun isReqActive(
        req: BuildRequirement,
        city: ClientCity?,
        player: ClientPlayer?,
        game: ClientGameState
    ): Boolean {
        val rawActive: Boolean = when (req.kind) {
            FreecivReqKinds.NONE -> true

            FreecivReqKinds.ADVANCE -> {
                if (req.value <= 0) {
                    true // A_NONE
                } else if (req.range >= FreecivReqRanges.WORLD) {
                    req.value in game.globalKnownTechIds ||
                        game.players.values.any { req.value in it.knownTechIds }
                } else {
                    if (player == null) return true
                    req.value in player.knownTechIds
                }
            }

            FreecivReqKinds.GOVERNMENT -> {
                if (player == null || player.governmentId < 0) return true
                player.governmentId == req.value
            }

            FreecivReqKinds.IMPROVEMENT, FreecivReqKinds.SITE -> {
                when (req.range) {
                    FreecivReqRanges.LOCAL, FreecivReqRanges.CITY -> {
                        if (city == null) return true
                        req.value in city.buildings
                    }
                    FreecivReqRanges.PLAYER, FreecivReqRanges.TEAM, FreecivReqRanges.ALLIANCE -> {
                        if (player == null) return true
                        game.cities.values.any { it.ownerId == player.id && req.value in it.buildings }
                    }
                    FreecivReqRanges.CONTINENT -> {
                        if (player == null) return true
                        game.cities.values.any { it.ownerId == player.id && req.value in it.buildings }
                    }
                    FreecivReqRanges.WORLD -> {
                        val owner = game.greatWonderOwners[req.value]
                        (owner != null && owner >= 0) ||
                            game.cities.values.any { req.value in it.buildings }
                    }
                    else -> return true
                }
            }

            FreecivReqKinds.MINSIZE -> {
                if (city == null) return true
                city.size >= req.value
            }

            FreecivReqKinds.MINYEAR -> {
                game.year >= req.value
            }

            FreecivReqKinds.MINTECHS -> {
                if (player == null) return true
                player.knownTechIds.size >= req.value
            }

            FreecivReqKinds.TERRAIN -> {
                if (city == null || !hasMapTiles(game)) return true
                tilesInRange(city, req.range, game).any { it.terrainId == req.value }
            }

            FreecivReqKinds.TERRAINCLASS -> {
                if (city == null || !hasMapTiles(game)) return true
                tilesInRange(city, req.range, game).any { inferTerrainClass(it, game) == req.value }
            }

            FreecivReqKinds.TERRFLAG -> {
                if (city == null || !hasMapTiles(game) || game.rulesetTerrains.isEmpty()) return true
                val hasAnyFlagInfo = game.rulesetTerrains.values.any { it.terrainFlagIds.isNotEmpty() }
                if (!hasAnyFlagInfo) return true
                tilesInRange(city, req.range, game).any { tile ->
                    val flags = game.rulesetTerrains[tile.terrainId]?.terrainFlagIds ?: emptySet()
                    req.value in flags
                }
            }

            FreecivReqKinds.EXTRA -> {
                if (city == null || !hasMapTiles(game)) return true
                val extraName = game.rulesetExtraNames[req.value]
                val mappedVoxelExtra = mapExtraNameToVoxel(extraName)
                tilesInRange(city, req.range, game).any { tile ->
                    req.value in tile.rawExtraIds ||
                        (mappedVoxelExtra != null && mappedVoxelExtra in tile.extras)
                }
            }

            FreecivReqKinds.NATION -> {
                if (player == null || player.nationId < 0) return true
                player.nationId == req.value
            }

            else -> return true
        }

        return rawActive == req.present
    }

    private fun hasMapTiles(game: ClientGameState): Boolean =
        game.mapWidth > 0 && game.mapHeight > 0 && game.tiles.size >= game.mapWidth * game.mapHeight

    private fun inferTerrainClass(tile: MapTileState, game: ClientGameState): Int {
        game.rulesetTerrains[tile.terrainId]?.let { return it.tclass }
        val lower = tile.terrainName.lowercase()
        return if ("ocean" in lower || "lake" in lower || "coast" in lower || "deep" in lower) {
            FreecivTerrainClass.OCEAN
        } else {
            FreecivTerrainClass.LAND
        }
    }

    private fun mapExtraNameToVoxel(name: String?): VoxelExtraId? {
        if (name.isNullOrBlank()) return null
        return when (name.lowercase()) {
            "road" -> VoxelExtraId.ROAD
            "railroad", "maglev" -> VoxelExtraId.RAILROAD
            "irrigation" -> VoxelExtraId.IRRIGATION
            "mine", "oil well" -> VoxelExtraId.MINE
            "river" -> VoxelExtraId.RIVER
            "fortress", "fort" -> VoxelExtraId.FORTRESS
            "airbase", "airstrip" -> VoxelExtraId.AIRBASE
            "farmland" -> VoxelExtraId.FARMLAND
            else -> null
        }
    }

    internal fun tilesInRange(city: ClientCity, range: Int, game: ClientGameState): List<MapTileState> {
        val w = game.mapWidth
        val h = game.mapHeight
        if (w <= 0 || h <= 0 || game.tiles.isEmpty()) return emptyList()
        val center = game.tiles.getOrNull(city.y * w + city.x) ?: return emptyList()
        if (range == FreecivReqRanges.LOCAL || range == FreecivReqRanges.TILE || range == FreecivReqRanges.CITY) {
            return listOf(center)
        }

        val topo = game.topologyId
        val wrap = game.wrapId
        val isHex = MapTopology.isHex(topo)
        val isIso = (topo and MapTopology.TF_ISO) != 0
        val (cmx, cmy) = MapTopology.nativeToMap(city.x, city.y, w, topo)

        val result = ArrayList<MapTileState>(9)
        val seenIndices = HashSet<Int>(10)
        val centerIdx = city.y * w + city.x
        seenIndices.add(centerIdx)
        result.add(center)

        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                if (isHex) {
                    if (isIso && ((dx > 0 && dy < 0) || (dx < 0 && dy > 0))) continue
                    if (!isIso && ((dx > 0 && dy > 0) || (dx < 0 && dy < 0))) continue
                }
                if (range == FreecivReqRanges.CADJACENT && !isHex && dx != 0 && dy != 0) {
                    continue
                }
                val wrapped = MapTopology.mapToNative(cmx + dx, cmy + dy, w, h, topo, wrap) ?: continue
                val idx = wrapped.second * w + wrapped.first
                if (seenIndices.add(idx)) {
                    game.tiles.getOrNull(idx)?.let { result.add(it) }
                }
            }
        }
        return result
    }
}
