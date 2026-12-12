package com.example

import com.example.freeciv.model.BuildRequirement
import com.example.freeciv.model.ClientCity
import com.example.freeciv.model.ClientGameState
import com.example.freeciv.model.ClientPlayer
import com.example.freeciv.model.ClientUnit
import com.example.freeciv.model.ConnectionPhase
import com.example.freeciv.model.FreecivBuildingGenus
import com.example.freeciv.model.FreecivReqKinds
import com.example.freeciv.model.FreecivReqRanges
import com.example.freeciv.model.FreecivTerrainClass
import com.example.freeciv.model.MapTileState
import com.example.freeciv.model.MapTopology
import com.example.freeciv.model.RulesetBuildingInfo
import com.example.freeciv.model.RulesetTerrainInfo
import com.example.freeciv.model.RulesetUnitClassInfo
import com.example.freeciv.model.RulesetUnitInfo
import com.example.freeciv.model.UnitOrderType
import com.example.freeciv.net.FreecivActivityCodes
import com.example.freeciv.net.FreecivStrings
import com.example.freeciv.net.StandardTcpClient
import com.example.freeciv.net.TerrainMapper
import com.example.freeciv.ui.CityFoundingHelper
import com.example.freeciv.ui.CityProductionHelper
import com.example.freeciv.ui.SoloLaunchConfig
import com.example.freeciv.ui.UnitSelectionHelper
import com.example.voxel.TileVisibility
import com.example.voxel.VoxelExtraId
import com.example.voxel.VoxelTileId
import com.example.voxel.VoxelUnitId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreecivLobbyUnitTest {

    @Test
    fun `standard tcp client tracks pregame lobby players, ready state, running transitions, and reset`() {
        val client = StandardTcpClient()

        // Initial state before connection
        assertEquals(-1, client.state.value.myPlayerId)
        assertNull(client.state.value.myPlayer)
        assertEquals(ConnectionPhase.DISCONNECTED, client.state.value.connectionPhase)

        // Initial join reply without assigned player slot yet
        client.onJoinReply(accepted = true, connId = -1, message = "Welcome")
        assertEquals(ConnectionPhase.PREGAME_LOBBY, client.state.value.connectionPhase)
        assertEquals(-1, client.state.value.myPlayerId)
        assertNull(client.state.value.myPlayer)

        // Server sends CONN_INFO assigning player slot 1
        client.onJoinReply(accepted = true, connId = 1, message = "Player slot assigned")
        assertEquals(1, client.state.value.myPlayerId)

        // Populate human player + 3 AI players (aifill = 4)
        client.onPlayerInfo(1, "Player", "Romans", true, true, false, 50, 30, 60, 10, 0, 0, 20, 0)
        client.onPlayerInfo(0, "Caesar", "Greeks", false, true, false, 50, 30, 60, 10, 0, 0, 20, 0)
        client.onPlayerInfo(2, "Cleopatra", "Egyptians", false, true, false, 50, 30, 60, 10, 0, 0, 20, 0)
        client.onPlayerInfo(3, "Hannibal", "Carthaginians", false, true, false, 50, 30, 60, 10, 0, 0, 20, 0)
        assertEquals(4, client.state.value.players.size)
        assertEquals("Player", client.state.value.myPlayer?.name)
        assertTrue(client.state.value.myPlayer?.isHuman == true)

        // Player readiness toggles via PACKET_PLAYER_INFO
        client.onPlayerInfo(1, "Player", "Romans", true, true, true, 50, 30, 60, 10, 0, 0, 20, 0)
        assertTrue(client.state.value.myPlayer?.isReady == true)

        // Removing an AI player updates roster
        client.onPlayerRemoved(3)
        assertEquals(3, client.state.value.players.size)
        assertFalse(3 in client.state.value.players)

        // Map and game start transition phase to RUNNING
        client.onMapInfo(xsize = 20, ysize = 16, topologyId = 3, wrapId = 1)
        client.onGameInfo(turn = 1, year = -4000)
        assertEquals(ConnectionPhase.RUNNING, client.state.value.connectionPhase)
        assertEquals(320, client.state.value.tiles.size)
        assertEquals(3, client.state.value.topologyId)
        assertEquals(1, client.state.value.wrapId)

        // Duplicate onMapInfo while RUNNING preserves explored tiles
        client.onTileInfo(tileIdx = 42, terrainId = 0, known = 2, owner = 1, cityId = -1, extraMask = 0)
        assertEquals(TileVisibility.VISIBLE, client.state.value.tiles[42].visibility)
        client.onMapInfo(xsize = 20, ysize = 16, topologyId = 3, wrapId = 1)
        assertEquals(TileVisibility.VISIBLE, client.state.value.tiles[42].visibility)

        // Native Freeciv unit activity mapping
        client.onUnitInfo(id = 101, owner = 1, typeId = 0, tileIdx = 42, hp = 10, movesLeft = 3, activity = FreecivActivityCodes.EXPLORE)
        assertEquals(UnitOrderType.EXPLORE, client.state.value.units[101]?.order)

        // Subsequent join/conn update (e.g., shuffle_players on game start) must keep RUNNING phase
        client.onJoinReply(accepted = true, connId = 2, message = "Shuffled")
        assertEquals(ConnectionPhase.RUNNING, client.state.value.connectionPhase)
        assertEquals(2, client.state.value.myPlayerId)

        // Disconnect clears players, tiles, and player slot cleanly
        client.disconnect()
        assertEquals(ConnectionPhase.DISCONNECTED, client.state.value.connectionPhase)
        assertEquals(-1, client.state.value.myPlayerId)
        assertTrue(client.state.value.players.isEmpty())
        assertTrue(client.state.value.tiles.isEmpty())
    }

    @Test
    fun `map topology converts isometric hex and square coordinates cleanly without gaps`() {
        val xsize = 20
        val ysize = 40
        val topoIsoHex = MapTopology.TF_ISO or MapTopology.TF_HEX

        val seenMapCoords = HashSet<Pair<Int, Int>>()
        for (ny in 0 until ysize) {
            for (nx in 0 until xsize) {
                val (mx, my) = MapTopology.nativeToMap(nx, ny, xsize, topoIsoHex)
                assertTrue("Duplicate map coord ($mx, $my)", seenMapCoords.add(mx to my))
                val roundTrip = MapTopology.mapToNative(mx, my, xsize, ysize, topoIsoHex, MapTopology.WRAP_X)
                assertEquals(nx to ny, roundTrip)
            }
        }

        // Verify a 1-step radius around (10, 20) in map space maps back cleanly to native neighbors
        val (cmx, cmy) = MapTopology.nativeToMap(10, 20, xsize, topoIsoHex)
        val nNeighbor = MapTopology.mapToNative(cmx, cmy - 1, xsize, ysize, topoIsoHex, MapTopology.WRAP_X)
        val sNeighbor = MapTopology.mapToNative(cmx, cmy + 1, xsize, ysize, topoIsoHex, MapTopology.WRAP_X)
        val wNeighbor = MapTopology.mapToNative(cmx - 1, cmy, xsize, ysize, topoIsoHex, MapTopology.WRAP_X)
        val eNeighbor = MapTopology.mapToNative(cmx + 1, cmy, xsize, ysize, topoIsoHex, MapTopology.WRAP_X)
        assertNotNull(nNeighbor)
        assertNotNull(sNeighbor)
        assertNotNull(wNeighbor)
        assertNotNull(eNeighbor)

        // Nearest step respects WrapX seam
        val wrappedStep = MapTopology.nearestStep(0, 10, xsize - 1, 10, xsize, ysize, 0, MapTopology.WRAP_X)
        assertEquals(xsize - 1 to 10, wrappedStep?.let { it.nextX to it.nextY })
    }

    @Test
    fun `unit selection helper autoselects next movable unit when moves are exhausted or busy`() {
        val u1 = ClientUnit(10, 0, 0, "Settlers", VoxelUnitId.SETTLERS, 5, 5, 20, 20, movesLeft = 3, maxMoves = 3)
        val u2 = ClientUnit(20, 0, 1, "Warriors", VoxelUnitId.WARRIORS, 8, 6, 10, 10, movesLeft = 3, maxMoves = 3)
        val u3 = ClientUnit(30, 0, 2, "Diplomat", VoxelUnitId.DIPLOMAT, 9, 7, 10, 10, movesLeft = 12, maxMoves = 12)

        val baseState = ClientGameState(
            connectionPhase = ConnectionPhase.RUNNING,
            turn = 1,
            myPlayerId = 0,
            mapWidth = 20,
            mapHeight = 20,
            units = mapOf(10 to u1, 20 to u2, 30 to u3)
        )

        // 1. Exhausting u1 moves autoselects u2
        val afterMoveExhaust = baseState.copy(
            units = mapOf(10 to u1.copy(movesLeft = 0, x = 6, y = 5), 20 to u2, 30 to u3)
        )
        val outcome1 = UnitSelectionHelper.resolveSelection(baseState, afterMoveExhaust, prevSelectedUnitId = 10, prevSelectedTile = 5 to 5)
        assertEquals(20, outcome1.selectedUnitId)
        assertEquals(8 to 6, outcome1.selectedTile)
        assertEquals(8 to 6, outcome1.focusTile)

        // 2. Putting u2 on Fortifying autoselects u3
        val afterFortify = afterMoveExhaust.copy(
            units = mapOf(
                10 to u1.copy(movesLeft = 0, x = 6, y = 5),
                20 to u2.copy(order = UnitOrderType.FORTIFYING),
                30 to u3
            )
        )
        val outcome2 = UnitSelectionHelper.resolveSelection(afterMoveExhaust, afterFortify, prevSelectedUnitId = 20, prevSelectedTile = 8 to 6)
        assertEquals(30, outcome2.selectedUnitId)
        assertEquals(9 to 7, outcome2.selectedTile)

        // 3. Partial move keeps unit selected and updates selectedTile
        val partialMove = baseState.copy(
            units = mapOf(10 to u1, 20 to u2, 30 to u3.copy(movesLeft = 9, x = 10, y = 7))
        )
        val outcome3 = UnitSelectionHelper.resolveSelection(baseState, partialMove, prevSelectedUnitId = 30, prevSelectedTile = 9 to 7)
        assertEquals(30, outcome3.selectedUnitId)
        assertEquals(10 to 7, outcome3.selectedTile)

        // 4. Exhausting last movable unit keeps viewing that unit at its final tile
        val allDone = afterFortify.copy(
            units = mapOf(
                10 to u1.copy(movesLeft = 0),
                20 to u2.copy(movesLeft = 0, order = UnitOrderType.FORTIFIED),
                30 to u3.copy(movesLeft = 0, x = 11, y = 7)
            )
        )
        val outcome4 = UnitSelectionHelper.resolveSelection(afterFortify, allDone, prevSelectedUnitId = 30, prevSelectedTile = 9 to 7)
        assertEquals(30, outcome4.selectedUnitId)
        assertEquals(11 to 7, outcome4.selectedTile)
    }

    @Test
    fun `solo launch config and client game state defaults match expected aifill`() {
        val soloConfig = SoloLaunchConfig()
        assertEquals(3, soloConfig.aiCount)
        assertEquals(4, soloConfig.aiCount + 1)
        assertEquals("Player", soloConfig.playerName)
        assertEquals("civ2civ3", soloConfig.ruleset)
        assertEquals("normal", soloConfig.aiDifficulty)

        val stateWithUnassignedSlot = ClientGameState(
            connectionPhase = ConnectionPhase.PREGAME_LOBBY,
            myPlayerId = -1,
            players = mapOf(
                0 to ClientPlayer(0, "Player", "Romans", 0xC62828, isHuman = true, isReady = false)
            )
        )
        assertNull(stateWithUnassignedSlot.myPlayer)
    }

    @Test
    fun `fortified sentried and automated units count as having zero moves for selection while tired units stay manually selectable`() {
        val fortified = ClientUnit(1, 0, 0, "Warriors", VoxelUnitId.WARRIORS, 4, 4, 10, 10, movesLeft = 3, maxMoves = 3, order = UnitOrderType.FORTIFIED)
        val sentried = ClientUnit(2, 0, 0, "Phalanx", VoxelUnitId.PHALANX, 5, 4, 10, 10, movesLeft = 3, maxMoves = 3, order = UnitOrderType.SENTRY)
        val autoWorker = ClientUnit(3, 0, 1, "Workers", VoxelUnitId.WORKERS, 6, 4, 10, 10, movesLeft = 6, maxMoves = 6, order = UnitOrderType.AUTO_WORKER)
        val tired = ClientUnit(4, 0, 0, "Archers", VoxelUnitId.ARCHERS, 7, 4, 10, 10, movesLeft = 0, maxMoves = 3, order = UnitOrderType.IDLE)

        assertEquals(0, fortified.effectiveMovesLeft)
        assertEquals(0, sentried.effectiveMovesLeft)
        assertEquals(0, autoWorker.effectiveMovesLeft)
        assertEquals(0, tired.effectiveMovesLeft)
        assertFalse(fortified.isSelectableForAutoAdvance)
        assertFalse(sentried.isSelectableForAutoAdvance)
        assertFalse(autoWorker.isSelectableForAutoAdvance)
        assertFalse(tired.isSelectableForAutoAdvance)

        // At new turn start, fortified/sentried/automated units with movesLeft > 0 are NOT auto-selected
        val prevTurn = ClientGameState(
            connectionPhase = ConnectionPhase.RUNNING,
            turn = 1,
            myPlayerId = 0,
            mapWidth = 20,
            mapHeight = 20,
            units = mapOf(1 to fortified, 2 to sentried, 3 to autoWorker, 4 to tired)
        )
        val nextTurn = prevTurn.copy(turn = 2)
        val newTurnOutcome = UnitSelectionHelper.resolveSelection(prevTurn, nextTurn, prevSelectedUnitId = 1, prevSelectedTile = 4 to 4)
        assertNull(newTurnOutcome.selectedUnitId)

        // If the user manually selects a tired unit (movesLeft == 0), subsequent updates keep it selected
        val manualTiredOutcome = UnitSelectionHelper.resolveSelection(prevTurn, prevTurn, prevSelectedUnitId = 4, prevSelectedTile = 7 to 4)
        assertEquals(4, manualTiredOutcome.selectedUnitId)
        assertEquals(7 to 4, manualTiredOutcome.selectedTile)
    }

    @Test
    fun `freeciv string qualifier stripping and continuous topology wrapping handle seams cleanly`() {
        assertEquals("Workers", FreecivStrings.stripIntlQualifier("?unit:Workers"))
        assertEquals("Ceremonial Burial", FreecivStrings.stripIntlQualifier("?tech:Ceremonial Burial"))
        assertEquals("Grassland", FreecivStrings.stripIntlQualifier("Grassland"))

        val mapW = 20
        val mapH = 30
        val spacing = 10f
        // Orthogonal wrap X
        val (wx, wy) = MapTopology.wrapNative(-1, 5, mapW, mapH, MapTopology.WRAP_X)!!
        assertEquals(19, wx)
        assertEquals(5, wy)

        // Isometric-Hex continuous world round-trip across seam
        val topoIsoHex = MapTopology.TF_ISO or MapTopology.TF_HEX
        val (pxX, pxZ) = MapTopology.worldPeriodX(mapW, topoIsoHex, spacing)
        val (pyX, pyZ) = MapTopology.worldPeriodY(mapH, topoIsoHex, spacing)
        assertTrue(pxX > 0f && pyX > 0f)

        val (worldX, worldZ) = MapTopology.continuousNativeToWorld(10f, 14f, mapW, mapH, topoIsoHex, spacing)
        val (contX, contY) = MapTopology.worldToContinuousNative(
            worldX + pxX - pyX,
            worldZ + pxZ - pyZ,
            mapW,
            mapH,
            topoIsoHex,
            spacing
        )
        assertEquals(10f + mapW, contX, 0.01f)
        assertEquals(14f - mapH, contY, 0.01f)
        val (roundX, roundZ) = MapTopology.continuousNativeToWorld(contX, contY, mapW, mapH, topoIsoHex, spacing)
        assertEquals(worldX + pxX - pyX, roundX, 0.01f)
        assertEquals(worldZ + pxZ - pyZ, roundZ, 0.01f)
    }

    @Test
    fun `city production helper filters units and buildings by techs, obsoletion, wonders, city buildings, and terrain`() {
        val landClass = RulesetUnitClassInfo(id = 0, name = "Land", buildAnywhere = true)
        val seaClass = RulesetUnitClassInfo(id = 1, name = "Sea", buildAnywhere = false)

        val grass = RulesetTerrainInfo(1, "Grassland", 2, 0, 0, 1, 0, tclass = FreecivTerrainClass.LAND, nativeUnitClasses = setOf(0))
        val ocean = RulesetTerrainInfo(2, "Ocean", 1, 0, 2, 1, 0, tclass = FreecivTerrainClass.OCEAN, nativeUnitClasses = setOf(1))
        val lake = RulesetTerrainInfo(3, "Lake", 2, 0, 2, 1, 0, tclass = FreecivTerrainClass.OCEAN, nativeUnitClasses = setOf(1))

        // Tech IDs: 1 = Bronze Working, 2 = Map Making, 3 = Gunpowder, 4 = Construction, 5 = Currency, 6 = Banking, 7 = Rocketry
        val warriors = RulesetUnitInfo(
            id = 1, name = "Warriors", visualId = VoxelUnitId.WARRIORS,
            buildCost = 10, attack = 1, defense = 1, hp = 10, moveRate = 3,
            obsoletedById = 2, unitClassId = 0
        )
        val musketeers = RulesetUnitInfo(
            id = 2, name = "Musketeers", visualId = VoxelUnitId.MUSKETEERS,
            buildCost = 30, attack = 3, defense = 3, hp = 20, moveRate = 3,
            techReqId = 3, unitClassId = 0,
            buildReqs = listOf(BuildRequirement(FreecivReqKinds.ADVANCE, 3, FreecivReqRanges.PLAYER, true))
        )
        val trireme = RulesetUnitInfo(
            id = 3, name = "Trireme", visualId = VoxelUnitId.TRIREME,
            buildCost = 40, attack = 1, defense = 1, hp = 10, moveRate = 9,
            techReqId = 2, unitClassId = 1,
            buildReqs = listOf(BuildRequirement(FreecivReqKinds.ADVANCE, 2, FreecivReqRanges.PLAYER, true))
        )
        val nuclear = RulesetUnitInfo(
            id = 4, name = "Nuclear", visualId = VoxelUnitId.WARRIORS,
            buildCost = 160, attack = 99, defense = 0, hp = 10, moveRate = 24,
            techReqId = 7, unitClassId = 0, requiresNukeEnabled = true,
            buildReqs = listOf(BuildRequirement(FreecivReqKinds.ADVANCE, 7, FreecivReqRanges.PLAYER, true))
        )
        val barbarianLeader = RulesetUnitInfo(
            id = 5, name = "Barbarian Leader", visualId = VoxelUnitId.WARRIORS,
            buildCost = 40, attack = 0, defense = 0, hp = 10, moveRate = 6,
            unitClassId = 0, noBuild = true, barbarianOnly = true
        )

        val marketplace = RulesetBuildingInfo(
            id = 10, name = "Marketplace", buildCost = 60, upkeep = 0,
            reqs = listOf(BuildRequirement(FreecivReqKinds.ADVANCE, 5, FreecivReqRanges.PLAYER, true))
        )
        val bank = RulesetBuildingInfo(
            id = 11, name = "Bank", buildCost = 80, upkeep = 2,
            reqs = listOf(
                BuildRequirement(FreecivReqKinds.ADVANCE, 6, FreecivReqRanges.PLAYER, true),
                BuildRequirement(FreecivReqKinds.IMPROVEMENT, 10, FreecivReqRanges.CITY, true)
            )
        )
        val aqueduct = RulesetBuildingInfo(
            id = 12, name = "Aqueduct", buildCost = 60, upkeep = 1,
            reqs = listOf(
                BuildRequirement(FreecivReqKinds.ADVANCE, 4, FreecivReqRanges.PLAYER, true),
                BuildRequirement(FreecivReqKinds.EXTRA, 0, FreecivReqRanges.ADJACENT, false), // no River
                BuildRequirement(FreecivReqKinds.TERRAIN, 3, FreecivReqRanges.ADJACENT, false) // no Lake
            )
        )
        val aqueductRiver = RulesetBuildingInfo(
            id = 13, name = "Aqueduct, River", buildCost = 20, upkeep = 0,
            reqs = listOf(
                BuildRequirement(FreecivReqKinds.EXTRA, 0, FreecivReqRanges.ADJACENT, true),
                BuildRequirement(FreecivReqKinds.TERRAIN, 3, FreecivReqRanges.ADJACENT, false)
            )
        )
        val colossus = RulesetBuildingInfo(
            id = 14, name = "Colossus", buildCost = 200, upkeep = 0, isWonder = true,
            genus = FreecivBuildingGenus.GREAT_WONDER,
            reqs = listOf(BuildRequirement(FreecivReqKinds.ADVANCE, 1, FreecivReqRanges.PLAYER, true)),
            obsReqs = listOf(BuildRequirement(FreecivReqKinds.ADVANCE, 3, FreecivReqRanges.PLAYER, true))
        )
        val palace = RulesetBuildingInfo(
            id = 15, name = "Palace", buildCost = 70, upkeep = 0, isWonder = true,
            genus = FreecivBuildingGenus.SMALL_WONDER
        )
        val manhattan = RulesetBuildingInfo(
            id = 16, name = "Manhattan Project", buildCost = 600, upkeep = 0, isWonder = true,
            genus = FreecivBuildingGenus.GREAT_WONDER
        )

        // 5x5 map: city at (2, 2) on Grassland, adjacent River at (3, 2) and Ocean at (2, 3)
        val w = 5
        val h = 5
        val tiles = MutableList(w * h) { idx ->
            val tx = idx % w
            val ty = idx / w
            when {
                tx == 2 && ty == 3 -> MapTileState(tx, ty, 2, "Ocean", VoxelTileId.OCEAN)
                tx == 3 && ty == 2 -> MapTileState(tx, ty, 1, "Grassland", VoxelTileId.MEADOW, extras = setOf(VoxelExtraId.RIVER), rawExtraIds = setOf(0))
                else -> MapTileState(tx, ty, 1, "Grassland", VoxelTileId.MEADOW)
            }
        }

        val player0 = ClientPlayer(
            id = 0, name = "Player", nationName = "Romans", colorHex = 0xC62828, isHuman = true,
            knownTechIds = setOf(1, 2, 4, 5, 6) // knows Bronze, Map Making, Construction, Currency, Banking (NOT Gunpowder=3 or Rocketry=7)
        )
        val city = ClientCity(
            id = 100, name = "Rome", ownerId = 0, x = 2, y = 2, size = 4,
            foodStock = 0, foodNeed = 40, shieldStock = 0, prodCost = 10, prodName = "Warriors",
            prodIsUnit = true, prodKindId = 1, surplusFood = 2, surplusShields = 2, tradeTotal = 3,
            goldPerTurn = 1, sciencePerTurn = 2, luxuryPerTurn = 0, happyCitizens = 1, contentCitizens = 3, unhappyCitizens = 0,
            buildings = setOf(10) // Marketplace built
        )
        val otherPalaceCity = city.copy(id = 101, name = "Athens", ownerId = 1, x = 0, y = 0, buildings = setOf(15))

        val game = ClientGameState(
            connectionPhase = ConnectionPhase.RUNNING,
            myPlayerId = 0,
            mapWidth = w,
            mapHeight = h,
            tiles = tiles,
            players = mapOf(0 to player0),
            cities = mapOf(100 to city, 101 to otherPalaceCity),
            rulesetUnitClasses = mapOf(0 to landClass, 1 to seaClass),
            rulesetTerrains = mapOf(1 to grass, 2 to ocean, 3 to lake),
            rulesetExtraNames = mapOf(0 to "River"),
            rulesetUnits = mapOf(1 to warriors, 2 to musketeers, 3 to trireme, 4 to nuclear, 5 to barbarianLeader),
            rulesetBuildings = mapOf(
                10 to marketplace, 11 to bank, 12 to aqueduct, 13 to aqueductRiver,
                14 to colossus, 15 to palace, 16 to manhattan
            ),
            nukeEnablingBuildingIds = setOf(16)
        )

        val buildableUnits = CityProductionHelper.filterBuildableUnits(city, game).map { it.name }
        assertEquals(listOf("Warriors", "Trireme"), buildableUnits)

        val buildableBuildings = CityProductionHelper.filterBuildableBuildings(city, game).map { it.name }
        // Marketplace excluded (already built); Aqueduct excluded (adjacent River); Bank included (Currency+Banking+Marketplace);
        // Aqueduct, River included; Colossus included; Palace included (owned by player 1, not 0); Manhattan included
        assertEquals(
            listOf("Aqueduct, River", "Palace", "Bank", "Colossus", "Manhattan Project"),
            buildableBuildings
        )

        // Landlocked city cannot build Trireme; researching Gunpowder obsoletes Warriors and Colossus
        val landlockedTiles = tiles.toMutableList().apply {
            this[3 * w + 2] = MapTileState(2, 3, 1, "Grassland", VoxelTileId.MEADOW)
        }
        val upgradedGame = game.copy(
            tiles = landlockedTiles,
            players = mapOf(0 to player0.copy(knownTechIds = setOf(1, 2, 3, 4, 5, 6, 7))),
            greatWonderOwners = mapOf(14 to 1, 16 to 0), // Colossus owned by player 1, Manhattan built by player 0
            cities = mapOf(100 to city.copy(buildings = setOf(10, 15))) // Palace built by player 0
        )
        val upgradedUnits = CityProductionHelper.filterBuildableUnits(city, upgradedGame).map { it.name }
        assertEquals(listOf("Musketeers", "Nuclear"), upgradedUnits)

        val upgradedBuildings = CityProductionHelper.filterBuildableBuildings(city, upgradedGame).map { it.name }
        // Colossus & Manhattan excluded (greatWonderOwners), Palace excluded (Small Wonder already built by player 0)
        assertEquals(listOf("Aqueduct, River", "Bank"), upgradedBuildings)
    }

    @Test
    fun `standard tcp client decodes enriched ruleset reqs, effects, wonder ownership, and built city buildings`() {
        val client = StandardTcpClient()
        client.onMapInfo(xsize = 8, ysize = 8, topologyId = 0, wrapId = 1)
        client.onRulesetExtra(id = 0, ruleName = "River")
        client.onRulesetTerrainFlag(id = 0, name = "FreshWater")
        client.onRulesetUnitClass(id = 1, name = "Sea", buildAnywhere = false)
        client.onRulesetTerrain(
            id = 2, name = "Ocean", food = 1, shield = 0, trade = 2, moveCost = 1, defBonus = 0,
            tclass = FreecivTerrainClass.OCEAN, nativeClasses = intArrayOf(1), flagIds = intArrayOf()
        )
        // Building 16 = Manhattan Project (GreatWonder, genus=0)
        client.onRulesetBuilding(
            id = 16, name = "Manhattan Project", cost = 600, upkeep = 0, isWonder = true,
            genus = FreecivBuildingGenus.GREAT_WONDER,
            reqInts = intArrayOf(FreecivReqKinds.ADVANCE, 7, FreecivReqRanges.PLAYER, 1),
            obsInts = intArrayOf(),
            helpText = "Enables nukes"
        )
        // Effect EFT_ENABLE_NUKE = 4 referencing Building 16
        client.onRulesetEffectInfo(effectType = 4, reqInts = intArrayOf(FreecivReqKinds.IMPROVEMENT, 16, FreecivReqRanges.WORLD, 1))
        client.onRulesetUnit(
            id = 4, name = "Nuclear", cost = 160, atk = 99, def = 0, hp = 10, moveRate = 24,
            obsoletedBy = -1, unitClassId = 0, noBuild = false, barbarianOnly = false,
            uniqueUnit = false, requiresNuke = false,
            reqInts = intArrayOf(FreecivReqKinds.ADVANCE, 7, FreecivReqRanges.PLAYER, 1)
        )
        client.onUnitNukeFlag(unitId = 4)

        client.onGameWorldInfo(wonderPairs = intArrayOf(16, 1), globalKnownTechs = intArrayOf(1, 7))
        client.onCityInfo(
            id = 10, name = "Capital", owner = 0, tileIdx = 9, size = 5,
            foodStock = 10, foodNeed = 60, shieldStock = 12, prodCost = 40,
            prodIsUnit = true, prodKind = 4, surplusFood = 2, surplusShields = 3, trade = 5,
            goldPerTurn = 2, sciencePerTurn = 3, luxuryPerTurn = 0, happy = 1, content = 4, unhappy = 0,
            isShortInfo = false, builtBuildings = intArrayOf(1, 10)
        )

        val st = client.state.value
        assertEquals(setOf(16), st.nukeEnablingBuildingIds)
        assertTrue(st.rulesetUnits[4]?.requiresNukeEnabled == true)
        assertEquals(7, st.rulesetUnits[4]?.techReqId)
        assertEquals(1, st.greatWonderOwners[16])
        assertEquals(setOf(1, 7), st.globalKnownTechIds)
        assertEquals(setOf(1, 10), st.cities[10]?.buildings)
        assertEquals(false, st.rulesetUnitClasses[1]?.buildAnywhere)
        assertEquals("River", st.rulesetExtraNames[0])
        assertEquals("FreshWater", st.rulesetTerrainFlagNames[0])
    }

    @Test
    fun `solo server settings helper generates valid freeciv commands and sanitizes startunits`() {
        val config = com.example.freeciv.ui.SoloLaunchConfig(
            playerName = "Augustus",
            mapSizeKb = 4,
            aiCount = 7,
            aiDifficulty = "hard",
            topology = com.example.freeciv.ui.SoloTopologyMode.ISO_HEX,
            wrap = com.example.freeciv.ui.SoloWrapMode.TORUS,
            generator = com.example.freeciv.ui.SoloGeneratorMode.FRACTURE,
            landmassPct = 45,
            temperaturePct = 60,
            wetnessPct = 70,
            steepnessPct = 40,
            tinyIsles = true,
            separatePoles = false,
            specialsPerMil = 350,
            hutsCount = 25,
            fogOfWar = false,
            barbarians = com.example.freeciv.ui.SoloBarbarianMode.HORDES,
            scienceboxPct = 80,
            techLevel = 3,
            startUnits = "c!w1x#",
            startCity = true,
            nationset = com.example.freeciv.ui.SoloNationsetMode.CORE
        )
        val cmds = com.example.freeciv.ui.SoloServerSettingsHelper.buildSettingCommands(config)
        assertTrue(cmds.contains("set topology \"ISO|HEX\""))
        assertTrue(cmds.contains("set wrap \"WRAPX|WRAPY\""))
        assertTrue(cmds.contains("set generator FRACTURE"))
        assertTrue(cmds.contains("set size 4"))
        assertTrue(cmds.contains("set landmass 45"))
        assertTrue(cmds.contains("set tinyisles ENABLED"))
        assertTrue(cmds.contains("set separatepoles DISABLED"))
        assertTrue(cmds.contains("set fogofwar DISABLED"))
        assertTrue(cmds.contains("set barbarians HORDES"))
        assertTrue(cmds.contains("set sciencebox 80"))
        assertTrue(cmds.contains("set techlevel 3"))
        assertTrue(cmds.contains("set startunits \"cwx\""))
        assertTrue(cmds.contains("set startcity ENABLED"))
        assertTrue(cmds.contains("set nationset \"core\""))
        assertTrue(cmds.contains("set aifill 8"))
        assertTrue(cmds.contains("hard"))

        val initScript = com.example.freeciv.ui.SoloServerSettingsHelper.buildInitScript(config)
        assertTrue(initScript.endsWith("cmdlevel hack first\n"))
        assertEquals("ccwwx", com.example.freeciv.ui.SoloServerSettingsHelper.sanitizeStartUnits("123!"))
    }

    @Test
    fun `standard tcp client decodes governments, styles, nations, availability, and city name suggestions`() {
        val client = StandardTcpClient()
        client.onJoinReply(accepted = true, connId = 0, message = "Connected")
        client.onRulesetGovernment(id = 0, name = "?gov:Anarchy")
        client.onRulesetGovernment(id = 2, name = "?gov:Republic")
        client.onRulesetStyle(id = 0, name = "?style:European", ruleName = "European")
        client.onRulesetStyle(id = 1, name = "?style:Classical", ruleName = "Classical")

        client.onRulesetNation(
            id = 5,
            ruleName = "roman",
            adjective = "?nation:Roman",
            plural = "?plural:Romans",
            graphicStr = "f.italy",
            styleId = 1,
            leaderNames = arrayOf("?leader:Julius Caesar", "?leader:Livia Drusilla"),
            leaderIsMale = booleanArrayOf(true, false),
            isPlayable = true,
            barbarianType = 0,
            setIds = intArrayOf(0, 1)
        )
        client.onNationAvailability(pickable = booleanArrayOf(false, false, false, false, false, false), nationsetChange = false)

        // Negative player id safety + government + nation resolution
        client.onPlayerInfo(
            id = -2,
            name = "?plr:Tester",
            nation = "?nation:Roman",
            isHuman = true,
            isAlive = true,
            isReady = false,
            gold = 50,
            tax = 30,
            science = 60,
            luxury = 10,
            researching = 0,
            bulbs = 0,
            techCost = 20,
            score = 0,
            governmentId = 2,
            nationId = 5,
            isBarbarian = false,
            styleId = 1
        )
        // Random nation fallback when nationId < 0
        client.onPlayerInfo(
            id = 0,
            name = "Player",
            nation = "",
            isHuman = true,
            isAlive = true,
            isReady = false,
            gold = 50,
            tax = 30,
            science = 60,
            luxury = 10,
            researching = 0,
            bulbs = 0,
            techCost = 20,
            score = 0,
            governmentId = 2,
            nationId = -1
        )

        val st = client.state.value
        assertEquals("Republic", st.players[-2]?.government)
        assertEquals("Roman", st.players[-2]?.nationName)
        assertEquals(1, st.players[-2]?.styleId)
        assertEquals("Tester", st.players[-2]?.name)
        assertEquals("Random", st.players[0]?.nationName)
        assertEquals(false, st.rulesetNations[5]?.isPickable)
        assertEquals(2, st.rulesetNations[5]?.leaders?.size)
        assertEquals("Livia Drusilla", st.rulesetNations[5]?.leaders?.get(1)?.name)
        assertEquals(false, st.rulesetNations[5]?.leaders?.get(1)?.isMale)

        // City name suggestions update and clear on unit removal
        client.onUnitInfo(id = 77, owner = 0, typeId = 0, tileIdx = 0, hp = 10, movesLeft = 3, activity = 0)
        client.onCityNameSuggestion(unitId = 77, name = "?city:Roma")
        assertEquals("Roma", client.state.value.cityNameSuggestions[77])
        client.onUnitRemoved(77)
        assertNull(client.state.value.cityNameSuggestions[77])
    }

    @Test
    fun `nation catalog loader parses nationlist includes and ruleset metadata`() {
        val listText = """
            ; Commented out
            *include "nation/roman.ruleset"
            *include "nation/barbarian.ruleset"
        """.trimIndent()
        val includes = com.example.freeciv.data.NationCatalogLoader.parseIncludes(listText)
        assertEquals(listOf("nation/roman.ruleset", "nation/barbarian.ruleset"), includes)

        val romanRuleset = """
            [nation_roman]
            name=_("?nation:Roman")
            plural=_("?plural:Romans")
            groups="Ancient", "Mediterranean", "Core"
            style="Classical"
            is_playable=TRUE
            barbarian_type=NOT_A_BARBARIAN
            leaders = {
             "name", "sex"
             "Julius Caesar", "Male"
             "Livia Drusilla", "Female"
            }
        """.trimIndent()
        val parsed = com.example.freeciv.data.NationCatalogLoader.parseNationRuleset("nation/roman.ruleset", romanRuleset)
        assertNotNull(parsed)
        assertEquals("Roman", parsed!!.displayName)
        assertEquals("Romans", parsed.plural)
        assertEquals("Classical", parsed.styleName)
        assertTrue(parsed.isCore)
        assertEquals(listOf("Ancient", "Mediterranean"), parsed.groups)
        assertEquals(2, parsed.leaders.size)
        assertEquals("Julius Caesar", parsed.leaders[0].name)
        assertTrue(parsed.leaders[0].isMale)
        assertEquals("Livia Drusilla", parsed.leaders[1].name)
        assertFalse(parsed.leaders[1].isMale)

        val barbarianRuleset = """
            [nation_barbarian]
            name=_("Barbarian")
            plural=_("Barbarians")
            is_playable=FALSE
            barbarian_type=LAND_BARBARIAN
        """.trimIndent()
        assertNull(com.example.freeciv.data.NationCatalogLoader.parseNationRuleset("nation/barbarian.ruleset", barbarianRuleset))
    }

    @Test
    fun `terrain mapper preserves underlying terrain under cities and skips farm conversion`() {
        assertEquals(VoxelTileId.MEADOW, TerrainMapper.mapTerrainNameToVoxel("Grassland", hasCity = true, hasIrrigation = true, hasFarmland = true))
        assertEquals(VoxelTileId.PLAINS, TerrainMapper.mapTerrainNameToVoxel("Plains", hasCity = true, hasIrrigation = true))
        assertEquals(VoxelTileId.HILLS, TerrainMapper.mapTerrainNameToVoxel("Hills", hasCity = true))
        assertEquals(VoxelTileId.DESERT, TerrainMapper.mapTerrainNameToVoxel("Desert", hasCity = true))
        assertEquals(VoxelTileId.FOREST, TerrainMapper.mapTerrainNameToVoxel("Forest", hasCity = true))
        assertEquals(VoxelTileId.REDBARN, TerrainMapper.mapTerrainNameToVoxel("Grassland", hasCity = false, hasFarmland = true))
    }

    @Test
    fun `standard tcp client decodes citymindist and unit Cities capability`() {
        val client = StandardTcpClient()
        client.onRulesetUnit(id = 0, name = "Settlers", cost = 40, atk = 0, def = 1, hp = 20, moveRate = 3, unitClassId = 0)
        client.onUnitCitiesFlag(0)
        client.onRulesetUnit(id = 1, name = "Warriors", cost = 10, atk = 1, def = 1, hp = 10, moveRate = 3, unitClassId = 0)
        client.onGameInfo(turn = 1, year = -4000, cityMinDist = 3)

        val st = client.state.value
        assertEquals(3, st.cityMinDist)
        assertEquals(true, st.rulesetUnits[0]?.canFoundCity)
        assertEquals(false, st.rulesetUnits[1]?.canFoundCity)
    }

    @Test
    fun `city founding helper hides Found City on invalid tiles and respects wrapped citymindist`() {
        val w = 10
        val h = 6
        val tiles = MutableList(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            MapTileState(
                x = x,
                y = y,
                terrainId = 0,
                terrainName = "Grassland",
                visualTile = VoxelTileId.MEADOW,
                visibility = TileVisibility.VISIBLE
            )
        }
        // (2,2): Mountains with NoCities flag
        tiles[2 * w + 2] = tiles[2 * w + 2].copy(terrainId = 1, terrainName = "Mountains", visualTile = VoxelTileId.MOUNTAINS)
        // (3,2): Ocean
        tiles[2 * w + 3] = tiles[2 * w + 3].copy(terrainId = 2, terrainName = "Ocean", visualTile = VoxelTileId.OCEAN)
        // (4,2): Foreign tile
        tiles[2 * w + 4] = tiles[2 * w + 4].copy(ownerPlayerId = 2)
        // (5,2): Unexplored tile
        tiles[2 * w + 5] = tiles[2 * w + 5].copy(visibility = TileVisibility.UNEXPLORED)
        // (6,2): Existing city tile
        tiles[2 * w + 6] = tiles[2 * w + 6].copy(cityId = 50, ownerPlayerId = 1)

        fun testCity(id: Int, name: String, x: Int, y: Int) = ClientCity(
            id = id,
            name = name,
            ownerId = 1,
            x = x,
            y = y,
            size = 1,
            foodStock = 0,
            foodNeed = 20,
            shieldStock = 0,
            prodCost = 10,
            prodName = "Warriors",
            prodIsUnit = true,
            prodKindId = 1,
            surplusFood = 1,
            surplusShields = 1,
            tradeTotal = 1,
            goldPerTurn = 0,
            sciencePerTurn = 1,
            luxuryPerTurn = 0,
            happyCitizens = 0,
            contentCitizens = 1,
            unhappyCitizens = 0
        )

        val baseGame = ClientGameState(
            myPlayerId = 1,
            mapWidth = w,
            mapHeight = h,
            topologyId = 0,
            wrapId = MapTopology.WRAP_X,
            cityMinDist = 2,
            rulesetTerrainFlagNames = mapOf(7 to "NoCities"),
            rulesetTerrains = mapOf(
                0 to RulesetTerrainInfo(0, "Grassland", 2, 0, 0, 1, 0, FreecivTerrainClass.LAND, setOf(0), emptySet()),
                1 to RulesetTerrainInfo(1, "Mountains", 0, 1, 0, 3, 200, FreecivTerrainClass.LAND, setOf(0), setOf(7)),
                2 to RulesetTerrainInfo(2, "Ocean", 1, 0, 2, 1, 0, FreecivTerrainClass.OCEAN, emptySet(), emptySet())
            ),
            rulesetUnits = mapOf(
                0 to RulesetUnitInfo(0, "Settlers", VoxelUnitId.SETTLERS, 40, 0, 1, 20, 3, unitClassId = 0, canFoundCity = true),
                1 to RulesetUnitInfo(1, "Warriors", VoxelUnitId.WARRIORS, 10, 1, 1, 10, 3, unitClassId = 0, canFoundCity = false)
            ),
            cities = mapOf(50 to testCity(50, "Roma", 6, 2)),
            tiles = tiles
        )

        fun settlerAt(x: Int, y: Int, owner: Int = 1, typeId: Int = 0) = ClientUnit(
            id = 10,
            ownerId = owner,
            typeId = typeId,
            typeName = if (typeId == 0) "Settlers" else "Warriors",
            visualId = if (typeId == 0) VoxelUnitId.SETTLERS else VoxelUnitId.WARRIORS,
            x = x,
            y = y,
            hp = 20,
            maxHp = 20,
            movesLeft = 3,
            maxMoves = 3
        )

        // Valid open grassland far from Roma (6,2)
        assertTrue(CityFoundingHelper.canUnitFoundCity(settlerAt(0, 0), baseGame))
        // Non-settler Warriors cannot found
        assertFalse(CityFoundingHelper.canUnitFoundCity(settlerAt(0, 0, typeId = 1), baseGame))
        // Mountains (NoCities)
        assertFalse(CityFoundingHelper.canUnitFoundCity(settlerAt(2, 2), baseGame))
        // Ocean
        assertFalse(CityFoundingHelper.canUnitFoundCity(settlerAt(3, 2), baseGame))
        // Foreign territory
        assertFalse(CityFoundingHelper.canUnitFoundCity(settlerAt(4, 2), baseGame))
        // Unexplored tile
        assertFalse(CityFoundingHelper.canUnitFoundCity(settlerAt(5, 2), baseGame))
        // Existing city tile
        assertFalse(CityFoundingHelper.canUnitFoundCity(settlerAt(6, 2), baseGame))
        // Adjacent to Roma (7,2) within citymindist=2
        assertFalse(CityFoundingHelper.canUnitFoundCity(settlerAt(7, 2), baseGame))
        // Wrapped across X seam: city at (0,2), settler at (9,2) has Chebyshev dist 1 < 2
        val seamGame = baseGame.copy(cities = mapOf(51 to testCity(51, "Ostia", 0, 2)))
        assertFalse(CityFoundingHelper.canUnitFoundCity(settlerAt(9, 2), seamGame))
    }

    @Test
    fun `unowned tile sentinel 65535 becomes null owner and allows city founding while built-in TER_NO_CITIES blocks it`() {
        val client = StandardTcpClient()
        client.onJoinReply(accepted = true, connId = 0, message = "Joined")
        client.onMapInfo(xsize = 6, ysize = 6, topologyId = 0, wrapId = 1)
        client.onRulesetTerrain(
            id = 0, name = "Grassland", food = 2, shield = 0, trade = 0,
            moveCost = 1, defBonus = 0, tclass = FreecivTerrainClass.LAND,
            nativeClasses = intArrayOf(0), flagIds = intArrayOf()
        )
        client.onRulesetTerrain(
            id = 1, name = "Alpine", food = 0, shield = 1, trade = 0,
            moveCost = 3, defBonus = 200, tclass = FreecivTerrainClass.LAND,
            nativeClasses = intArrayOf(0), flagIds = intArrayOf(1) // built-in TER_NO_CITIES
        )
        client.onRulesetUnit(
            id = 0, name = "Settlers", cost = 40, atk = 0, def = 1,
            hp = 20, moveRate = 3, unitClassId = 0
        )
        client.onUnitCitiesFlag(0)
        client.onGameInfo(turn = 1, year = -4000, cityMinDist = 2)

        // Freeciv 3.2 sends MAP_TILE_OWNER_NULL (65535) for unowned tiles
        client.onTileInfo(tileIdx = 8, terrainId = 0, known = 2, owner = 65535, cityId = -1, extraMask = 0)
        client.onTileInfo(tileIdx = 9, terrainId = 1, known = 2, owner = 65535, cityId = -1, extraMask = 0)
        client.onUnitInfo(id = 101, owner = 0, typeId = 0, tileIdx = 8, hp = 20, movesLeft = 3, activity = 0)

        val st = client.state.value
        assertNull(st.tiles[8].ownerPlayerId)
        assertTrue(CityFoundingHelper.canUnitFoundCity(st.units[101], st))

        // Moving onto tile with built-in TER_NO_CITIES (1) must block city founding
        client.onUnitInfo(id = 101, owner = 0, typeId = 0, tileIdx = 9, hp = 20, movesLeft = 2, activity = 0)
        val stAlpine = client.state.value
        assertFalse(CityFoundingHelper.canUnitFoundCity(stAlpine.units[101], stAlpine))
    }
}
