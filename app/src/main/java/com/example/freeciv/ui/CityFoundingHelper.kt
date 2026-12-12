package com.example.freeciv.ui

import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.ClientUnit
import com.example.freeciv.model.FreecivTerrainClass
import com.example.freeciv.model.MapTopology
import com.example.voxel.TileVisibility
import com.example.voxel.VoxelUnitId
import kotlin.math.abs
import kotlin.math.max

/**
 * Validates Freeciv `city_can_be_built_here` rules on the client so the Found City button
 * and dialog automatically hide whenever the selected unit cannot legally found a city.
 */
object CityFoundingHelper {

    private const val TER_NO_CITIES_FLAG_ID = 1

    fun canUnitFoundCity(unit: ClientUnit?, game: ClientGameState): Boolean {
        if (unit == null) return false
        if (game.myPlayerId < 0 || unit.ownerId != game.myPlayerId) return false

        val hasRulesetFounders = game.rulesetUnits.values.any { it.canFoundCity }
        val rUnit = game.rulesetUnits[unit.typeId]
        val canFoundCapability = if (hasRulesetFounders) {
            rUnit?.canFoundCity == true
        } else {
            unit.visualId == VoxelUnitId.SETTLERS
        }
        if (!canFoundCapability) return false

        val w = game.mapWidth
        val h = game.mapHeight
        if (w <= 0 || h <= 0 || game.tiles.size < w * h) return false
        if (unit.x !in 0 until w || unit.y !in 0 until h) return false

        val tile = game.tiles[unit.y * w + unit.x]
        if (tile.visibility == TileVisibility.UNEXPLORED) return false

        // Cannot found on a tile that already contains a city
        if (tile.cityId != null || game.cities.values.any { it.x == unit.x && it.y == unit.y }) {
            return false
        }

        // Tile must be unowned or already owned by the settler's nation
        if (tile.ownerPlayerId != null && tile.ownerPlayerId != unit.ownerId) {
            return false
        }

        // Terrain restrictions: Ocean/Lake, NoCities flag (e.g. Mountains/Glacier), and unit nativity
        val rTer = game.rulesetTerrains[tile.terrainId]
        if (rTer != null && rTer.tclass == FreecivTerrainClass.OCEAN) {
            return false
        }
        if (!tile.visualTile.isLand) {
            return false
        }

        val noCitiesFlagIds = game.rulesetTerrainFlagNames
            .filterValues { it.equals("NoCities", ignoreCase = true) }
            .keys + TER_NO_CITIES_FLAG_ID
        if (rTer != null && noCitiesFlagIds.any { it in rTer.terrainFlagIds }) {
            return false
        }
        if (rTer != null && rUnit != null && rTer.nativeUnitClasses.isNotEmpty() &&
            rUnit.unitClassId >= 0 && rUnit.unitClassId !in rTer.nativeUnitClasses
        ) {
            return false
        }

        // Fallback terrain-name check when ruleset terrain flags haven't been loaded
        val lowerTerrain = tile.terrainName.lowercase()
        if ("ocean" in lowerTerrain || "lake" in lowerTerrain || "coast" in lowerTerrain ||
            "deep" in lowerTerrain || "inaccessible" in lowerTerrain
        ) {
            return false
        }
        if (rTer == null || rTer.terrainFlagIds.isEmpty()) {
            if ("mountain" in lowerTerrain || "glacier" in lowerTerrain || "arctic" in lowerTerrain || "ice" in lowerTerrain) {
                return false
            }
        }

        // Freeciv `citymindist`: no city within Chebyshev map distance < cityMinDist
        val minDist = game.cityMinDist.coerceAtLeast(1)
        val (umx, umy) = MapTopology.nativeToMap(unit.x, unit.y, w, game.topologyId)
        val minWx = if (MapTopology.hasWrapX(game.wrapId)) -1 else 0
        val maxWx = if (MapTopology.hasWrapX(game.wrapId)) 1 else 0
        val minWy = if (MapTopology.hasWrapY(game.wrapId)) -1 else 0
        val maxWy = if (MapTopology.hasWrapY(game.wrapId)) 1 else 0

        for (city in game.cities.values) {
            for (wy in minWy..maxWy) {
                for (wx in minWx..maxWx) {
                    val (cmx, cmy) = MapTopology.nativeToMap(city.x + wx * w, city.y + wy * h, w, game.topologyId)
                    val chebDist = max(abs(cmx - umx), abs(cmy - umy))
                    if (chebDist < minDist) {
                        return false
                    }
                }
            }
        }

        return true
    }
}
