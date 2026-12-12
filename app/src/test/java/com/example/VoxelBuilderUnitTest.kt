package com.example

import com.example.freeciv.model.ClientCity
import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.ClientPlayer
import com.example.freeciv.model.RulesetBuildingInfo
import com.example.freeciv.ui.CityBillboardFormatter
import com.example.voxel.MatchStyle
import com.example.voxel.NeighborSet
import com.example.voxel.VoxelBuilder
import com.example.voxel.VoxelCityBuilders
import com.example.voxel.VoxelExtraId
import com.example.voxel.VoxelImprovementsBuilder
import com.example.voxel.VoxelTerrainBuilders
import com.example.voxel.VoxelTileId
import com.example.voxel.VoxelUnitBuilders
import com.example.voxel.VoxelUnitId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoxelBuilderUnitTest {

    @Test
    fun `all 19 terrain tiles build non-empty valid voxel meshes`() {
        assertEquals(19, VoxelTileId.entries.size)
        val neighbors = NeighborSet(
            n = VoxelTileId.MEADOW,
            e = VoxelTileId.OCEAN,
            s = VoxelTileId.FOREST,
            w = VoxelTileId.DESERT
        )
        for (tile in VoxelTileId.entries) {
            val vb = VoxelBuilder()
            VoxelTerrainBuilders.buildTileInto(
                vb = vb,
                tileId = tile,
                neighbors = neighbors,
                matchStyle = MatchStyle.FULL,
                blendRadius = 3,
                includePlinth = true
            )
            val solidMesh = vb.solid.toMeshData()
            val waterMesh = vb.water.toMeshData()
            val totalTris = (solidMesh?.triangleCount ?: 0) + (waterMesh?.triangleCount ?: 0)
            assertTrue("${tile.name} should emit triangles", totalTris > 0)
            if (solidMesh != null) {
                assertEquals("${tile.name} indices should match triangles", solidMesh.triangleCount * 3, solidMesh.indices.size)
            }
        }
    }

    @Test
    fun `all 23 improvements and 51 units build valid voxel meshes`() {
        assertEquals(23, VoxelExtraId.entries.size)
        for (extra in VoxelExtraId.entries) {
            val vb = VoxelBuilder()
            VoxelImprovementsBuilder.buildImprovementsInto(vb, setOf(extra), VoxelTileId.MEADOW)
            val totalTris = (vb.solid.toMeshData()?.triangleCount ?: 0) + (vb.water.toMeshData()?.triangleCount ?: 0)
            assertTrue("${extra.name} should emit triangles", totalTris > 0)
        }

        assertEquals(51, VoxelUnitId.entries.size)
        for (unit in VoxelUnitId.entries) {
            val vbRed = VoxelBuilder()
            VoxelUnitBuilders.buildUnitInto(vbRed, unit, 0xC62828)
            val solidRed = vbRed.solid.toMeshData()
            assertNotNull("${unit.name} should emit solid mesh", solidRed)
            assertTrue("${unit.name} should emit triangles", solidRed!!.triangleCount > 0)

            val vbBlue = VoxelBuilder()
            VoxelUnitBuilders.buildUnitInto(vbBlue, unit, 0x1565C0)
            val solidBlue = vbBlue.solid.toMeshData()
            assertNotNull("${unit.name} should emit solid mesh for blue nation", solidBlue)
            assertEquals(solidRed.vertexCount, solidBlue!!.vertexCount)
            assertTrue(
                "${unit.name} should include nation flag color variation",
                !solidRed.vertices.contentEquals(solidBlue.vertices)
            )
        }
    }

    @Test
    fun `city builder scales buildings by city size and improvements on underlying terrain`() {
        val terrains = listOf(VoxelTileId.MEADOW, VoxelTileId.HILLS, VoxelTileId.DESERT, VoxelTileId.SWAMP)
        for (terrain in terrains) {
            val vbSmall = VoxelBuilder()
            VoxelCityBuilders.buildCityInto(vbSmall, terrain, citySize = 1, improvements = emptyList(), ownerColorHex = 0xC62828)
            val smallTris = (vbSmall.solid.toMeshData()?.triangleCount ?: 0) + (vbSmall.water.toMeshData()?.triangleCount ?: 0)
            assertTrue("Size 1 city on ${terrain.name} should emit geometry", smallTris > 0)

            val vbMid = VoxelBuilder()
            VoxelCityBuilders.buildCityInto(vbMid, terrain, citySize = 6, improvements = emptyList(), ownerColorHex = 0xC62828)
            val midTris = (vbMid.solid.toMeshData()?.triangleCount ?: 0) + (vbMid.water.toMeshData()?.triangleCount ?: 0)
            assertTrue("Size 6 city on ${terrain.name} should have more geometry than size 1", midTris > smallTris)

            val vbLarge = VoxelBuilder()
            VoxelCityBuilders.buildCityInto(vbLarge, terrain, citySize = 12, improvements = emptyList(), ownerColorHex = 0xC62828)
            val largeTris = (vbLarge.solid.toMeshData()?.triangleCount ?: 0) + (vbLarge.water.toMeshData()?.triangleCount ?: 0)
            assertTrue("Size 12 city on ${terrain.name} should have more geometry than size 6", largeTris > midTris)
        }

        val vbBase = VoxelBuilder()
        VoxelCityBuilders.buildCityInto(vbBase, VoxelTileId.MEADOW, citySize = 4, improvements = emptyList(), ownerColorHex = 0x1565C0)
        val baseTris = (vbBase.solid.toMeshData()?.triangleCount ?: 0) + (vbBase.water.toMeshData()?.triangleCount ?: 0)

        val vbImproved = VoxelBuilder()
        VoxelCityBuilders.buildCityInto(
            vbImproved,
            VoxelTileId.MEADOW,
            citySize = 4,
            improvements = listOf("Palace", "City Walls", "Aqueduct", "Cathedral", "Factory", "Pyramids"),
            ownerColorHex = 0x1565C0
        )
        val improvedTris = (vbImproved.solid.toMeshData()?.triangleCount ?: 0) + (vbImproved.water.toMeshData()?.triangleCount ?: 0)
        assertTrue("City improvements and wonders should add extra buildings", improvedTris > baseTris)
    }

    @Test
    fun `city buildings sit cleanly on top of terrain heights`() {
        val terrains = listOf(
            VoxelTileId.MEADOW,
            VoxelTileId.PLAINS,
            VoxelTileId.HILLS,
            VoxelTileId.MOUNTAINS,
            VoxelTileId.DESERT,
            VoxelTileId.SWAMP,
            VoxelTileId.TUNDRA,
            VoxelTileId.ICE
        )
        val plazaByTerrain = mutableMapOf<VoxelTileId, Float>()
        val peakByTerrain = mutableMapOf<VoxelTileId, Float>()

        for (terrain in terrains) {
            val vbTerrain = VoxelBuilder(trackGround = true)
            VoxelTerrainBuilders.buildTileInto(vbTerrain, terrain, null, MatchStyle.NONE, 1, includePlinth = false)
            val heights = vbTerrain.groundHeights
            assertNotNull("Ground heights should be tracked for ${terrain.name}", heights)
            assertTrue("All 400 terrain cells should record ground height for ${terrain.name}", heights!!.all { it > Float.NEGATIVE_INFINITY })

            val (_, centerMaxY) = VoxelTerrainBuilders.surfaceHeightRange(heights, 0f, 0f, 2.3f, 2.3f)
            val vbCity = VoxelBuilder()
            val plazaY = VoxelCityBuilders.buildCityInto(
                vb = vbCity,
                tileId = terrain,
                citySize = 5,
                improvements = listOf("Palace", "City Walls", "Aqueduct"),
                ownerColorHex = 0xC62828,
                groundHeights = heights
            )
            val cityPeakY = vbCity.solid.maxVertexY()
            assertTrue("${terrain.name} city plaza ($plazaY) must sit on top of center terrain ($centerMaxY)", plazaY > centerMaxY)
            assertTrue("${terrain.name} city peak ($cityPeakY) must rise well above plaza ($plazaY)", cityPeakY > plazaY + 1.0f)
            plazaByTerrain[terrain] = plazaY
            peakByTerrain[terrain] = cityPeakY
        }

        assertTrue(
            "City on HILLS should sit higher than city on MEADOW",
            peakByTerrain.getValue(VoxelTileId.HILLS) > peakByTerrain.getValue(VoxelTileId.MEADOW) + 0.35f
        )
        assertTrue(
            "City on MOUNTAINS should sit higher than city on MEADOW",
            plazaByTerrain.getValue(VoxelTileId.MOUNTAINS) > plazaByTerrain.getValue(VoxelTileId.MEADOW) + 0.50f
        )
    }

    @Test
    fun `city vital statistics and billboard formatting compute accurately for own and foreign cities`() {
        val ownCity = ClientCity(
            id = 101,
            name = "Rome",
            ownerId = 0,
            x = 4,
            y = 5,
            size = 6,
            foodStock = 18,
            foodNeed = 30,
            shieldStock = 15,
            prodCost = 30,
            prodName = "Granary",
            prodIsUnit = false,
            prodKindId = 2,
            surplusFood = 3,
            surplusShields = 5,
            tradeTotal = 9,
            goldPerTurn = 4,
            sciencePerTurn = 5,
            luxuryPerTurn = 0,
            happyCitizens = 2,
            contentCitizens = 3,
            unhappyCitizens = 1,
            buildings = setOf(1, 2),
            isShortInfo = false
        )
        assertEquals(3, ownCity.turnsToBuild())
        assertEquals(4, ownCity.turnsToGrow())
        assertFalse(ownCity.isInDisorder())

        val foreignShortCity = ClientCity(
            id = 202,
            name = "Athens",
            ownerId = 1,
            x = 8,
            y = 7,
            size = 4,
            foodStock = 0,
            foodNeed = 20,
            shieldStock = 0,
            prodCost = 40,
            prodName = "Settlers",
            prodIsUnit = true,
            prodKindId = 0,
            surplusFood = 0,
            surplusShields = 0,
            tradeTotal = 0,
            goldPerTurn = 0,
            sciencePerTurn = 0,
            luxuryPerTurn = 0,
            happyCitizens = 1,
            contentCitizens = 1,
            unhappyCitizens = 2,
            buildings = setOf(2),
            isShortInfo = true
        )
        assertNull(foreignShortCity.turnsToGrow())
        assertTrue(foreignShortCity.isInDisorder())

        val game = ClientGameState(
            myPlayerId = 0,
            players = mapOf(
                0 to ClientPlayer(id = 0, name = "Caesar", nationName = "Roman", colorHex = 0xC62828, isHuman = true),
                1 to ClientPlayer(id = 1, name = "Alexander", nationName = "Greek", colorHex = 0x1565C0, isHuman = false)
            ),
            rulesetBuildings = mapOf(
                1 to RulesetBuildingInfo(id = 1, name = "Palace", buildCost = 70, upkeep = 0),
                2 to RulesetBuildingInfo(id = 2, name = "City Walls", buildCost = 60, upkeep = 0)
            )
        )

        val ownStats = CityBillboardFormatter.buildStats(ownCity, game)
        assertTrue(ownStats.showDetailedStats)
        assertTrue(ownStats.isCapital)
        assertTrue(ownStats.hasWalls)
        assertEquals("Granary", ownStats.productionText)
        assertEquals("3t", ownStats.productionTurnsText)
        assertEquals(0.5f, ownStats.productionProgress, 0.001f)
        assertEquals("+3F", ownStats.foodSurplusText)
        assertEquals("4t", ownStats.growthText)
        assertEquals("+5S", ownStats.shieldSurplusText)
        assertEquals("9T", ownStats.tradeText)

        val foreignStats = CityBillboardFormatter.buildStats(foreignShortCity, game)
        assertFalse(foreignStats.showDetailedStats)
        assertFalse(foreignStats.isCapital)
        assertTrue(foreignStats.hasWalls)
        assertFalse(foreignStats.inDisorder)
        assertEquals("Greek", foreignStats.nationName)
    }
}
