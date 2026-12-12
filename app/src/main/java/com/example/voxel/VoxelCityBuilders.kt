package com.example.voxel

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Dynamically builds 3D voxel cities directly on top of the tile's real underlying terrain.
 * The number, architectural era, and height of urban buildings scale with `citySize`,
 * and every built improvement / wonder renders a distinct recognizable 3D structure
 * without replacing the underlying terrain beneath or around the city.
 */
object VoxelCityBuilders {

    private data class RectFootprint(val cx: Float, val cz: Float, val hw: Float, val hd: Float)

    private enum class CityArchitectureTheme {
        STANDARD,
        DESERT,
        COLD
    }

    fun buildCityInto(
        vb: VoxelBuilder,
        tileId: VoxelTileId,
        citySize: Int,
        improvements: Collection<String>,
        ownerColorHex: Int? = null,
        groundHeights: FloatArray? = null
    ): Float {
        val safeSize = max(1, citySize)
        val fallbackBaseY = when (tileId) {
            VoxelTileId.HILLS, VoxelTileId.MOUNTAINS -> 0.60f
            VoxelTileId.OCEAN, VoxelTileId.COAST, VoxelTileId.LAKE -> 0.24f
            else -> 0.27f
        }
        val heights = groundHeights ?: VoxelTerrainBuilders.defaultGroundHeights(tileId)

        fun localSurface(cx: Float, cz: Float, sx: Float, sz: Float): Pair<Float, Float> {
            val (minH, maxH) = VoxelTerrainBuilders.surfaceHeightRange(heights, cx, cz, sx, sz, fallbackBaseY)
            val localBase = maxH + 0.01f
            val localSkirt = min(minH - 0.14f, localBase - 0.16f)
            return localBase to localSkirt
        }

        val theme = when (tileId) {
            VoxelTileId.DESERT -> CityArchitectureTheme.DESERT
            VoxelTileId.TUNDRA, VoxelTileId.ICE -> CityArchitectureTheme.COLD
            else -> CityArchitectureTheme.STANDARD
        }

        val bannerRgb = ownerColorHex ?: 0xC62828
        val imprSet = improvements.map { it.trim().lowercase() }.toSet()
        val rng = DeterministicRng(
            safeSize * 7919 + tileId.ordinal * 313 + imprSet.size * 97 +
                imprSet.fold(17) { acc, s -> acc * 31 + s.hashCode() }
        )

        val occupied = ArrayList<RectFootprint>(28)
        fun canPlace(cx: Float, cz: Float, sx: Float, sz: Float, pad: Float = 0.16f): Boolean {
            val hw = sx * 0.5f + pad
            val hd = sz * 0.5f + pad
            for (r in occupied) {
                if (abs(cx - r.cx) < (hw + r.hw) && abs(cz - r.cz) < (hd + r.hd)) {
                    return false
                }
            }
            return true
        }

        fun reserve(cx: Float, cz: Float, sx: Float, sz: Float) {
            occupied.add(RectFootprint(cx, cz, sx * 0.5f, sz * 0.5f))
        }

        val plazaCol = when (theme) {
            CityArchitectureTheme.DESERT -> 0xd8c096
            CityArchitectureTheme.COLD -> 0x8e99a4
            CityArchitectureTheme.STANDARD -> if (safeSize >= 7) 0x9aa3ab else 0xafa798
        }
        val roadCol = when (theme) {
            CityArchitectureTheme.DESERT -> 0xc9af82
            CityArchitectureTheme.COLD -> 0x76808a
            CityArchitectureTheme.STANDARD -> 0x8f887b
        }

        // 1. Central courtyard resting strictly on top of local center terrain
        val (plazaBaseY, plazaSkirt) = localSurface(0f, 0f, 2.3f, 2.3f)
        val plazaH = plazaBaseY - plazaSkirt
        vb.addBox(0f, plazaSkirt + plazaH * 0.5f, 0f, 2.3f, plazaH, 2.3f, plazaCol)

        fun buildSteppedRoadAxis(maxReach: Float, width: Float, col: Int) {
            var pos = -maxReach
            while (pos <= maxReach + 0.01f) {
                if (abs(pos) >= 1.15f) {
                    val (minX, maxX) = VoxelTerrainBuilders.surfaceHeightRange(heights, pos, 0f, 0.50f, width, fallbackBaseY)
                    val rBot = minX - 0.04f
                    val rTop = maxX + 0.035f
                    vb.addBox(pos, (rBot + rTop) * 0.5f, 0f, 0.50f, max(0.06f, rTop - rBot), width, col)

                    val (minZ, maxZ) = VoxelTerrainBuilders.surfaceHeightRange(heights, 0f, pos, width, 0.50f, fallbackBaseY)
                    val zBot = minZ - 0.04f
                    val zTop = maxZ + 0.035f
                    vb.addBox(0f, (zBot + zTop) * 0.5f, pos, width, max(0.06f, zTop - zBot), 0.50f, col)
                }
                pos += 0.50f
            }
        }

        if (safeSize >= 2) {
            buildSteppedRoadAxis(3.55f, 0.52f, roadCol)
        }
        // Keep central square (where units stand) free from building encroachment
        reserve(0f, 0f, 2.35f, 2.35f)

        // Small nation flag post beside the town square so city allegiance is immediately readable
        val flagBaseY = max(plazaBaseY, localSurface(1.24f, -1.12f, 0.52f, 0.24f).first)
        if (flagBaseY > plazaSkirt) {
            val fStandH = flagBaseY - plazaSkirt
            vb.addBox(1.12f, plazaSkirt + fStandH * 0.5f, -1.12f, 0.14f, fStandH, 0.14f, plazaCol)
        }
        vb.addBox(1.12f, flagBaseY + 0.52f, -1.12f, 0.07f, 1.04f, 0.07f, 0x4e342e)
        vb.addBox(1.36f, flagBaseY + 0.88f, -1.12f, 0.44f, 0.24f, 0.05f, bannerRgb)
        vb.addBox(1.12f, flagBaseY + 1.06f, -1.12f, 0.11f, 0.09f, 0.11f, 0xfbc02d)

        // 2. Perimeter fortifications (walls / coastal defense / air defense)
        val hasGreatWall = "great wall" in imprSet
        val hasWalls = hasGreatWall || "city walls" in imprSet
        if (hasWalls) {
            buildCityWalls(vb, heights, fallbackBaseY, hasGreatWall, theme, bannerRgb)
        }
        if ("coastal defense" in imprSet) {
            val (bY, sY) = localSurface(-3.55f, 3.65f, 1.15f, 1.05f)
            buildCoastalDefense(vb, bY, sY)
            reserve(-3.55f, 3.65f, 1.15f, 1.05f)
        }
        if ("sam battery" in imprSet) {
            val (bY, sY) = localSurface(-3.65f, -3.65f, 1.05f, 1.05f)
            buildSamBattery(vb, bY, sY)
            reserve(-3.65f, -3.65f, 1.05f, 1.05f)
        }
        if ("sdi defense" in imprSet) {
            val (bY, sY) = localSurface(3.65f, -3.65f, 1.05f, 1.05f)
            buildSdiDefense(vb, bY, sY)
            reserve(3.65f, -3.65f, 1.05f, 1.05f)
        }

        // 3. Aqueduct / Sewer infrastructure along the rear-west margin
        val hasAqueduct = imprSet.any { it.startsWith("aqueduct") }
        if (hasAqueduct) {
            buildAqueduct(vb, heights, fallbackBaseY)
            reserve(-4.05f, 0f, 0.85f, 5.8f)
        }
        if ("sewer system" in imprSet) {
            val (bY, sY) = localSurface(0f, 3.65f, 1.15f, 0.95f)
            buildSewerSystem(vb, bY, sY)
            reserve(0f, 3.65f, 1.15f, 0.95f)
        }

        // 4. Capital Palace / Civic Hall (North-Center anchor)
        val hasPalace = "palace" in imprSet
        val hasEcclesPalace = "ecclesiastical palace" in imprSet
        when {
            hasPalace -> {
                val (bY, sY) = localSurface(0f, -2.70f, 2.35f, 1.65f)
                buildPalace(vb, 0f, -2.70f, bY, sY, theme, bannerRgb)
                reserve(0f, -2.70f, 2.35f, 1.65f)
            }
            hasEcclesPalace -> {
                val (bY, sY) = localSurface(0f, -2.70f, 2.15f, 1.60f)
                buildEcclesiasticalPalace(vb, 0f, -2.70f, bY, sY, bannerRgb)
                reserve(0f, -2.70f, 2.15f, 1.60f)
            }
            else -> {
                val (bY, sY) = localSurface(0f, -2.45f, 1.45f, 1.15f)
                buildCivicHall(vb, 0f, -2.45f, bY, sY, safeSize, theme, bannerRgb)
                reserve(0f, -2.45f, 1.45f, 1.15f)
            }
        }

        // 5. Distinct 3D structures for every built improvement & wonder
        val handled = HashSet<String>()
        fun takeIfPresent(vararg names: String): String? {
            for (n in names) {
                if (n in imprSet) {
                    handled.add(n)
                    return n
                }
            }
            return null
        }

        // Military Barracks
        val barracksName = takeIfPresent("barracks iii", "barracks ii", "barracks")
        if (barracksName != null) {
            val tier = when (barracksName) {
                "barracks iii" -> 3
                "barracks ii" -> 2
                else -> 1
            }
            val (bY, sY) = localSurface(-2.45f, -2.50f, 1.35f, 1.25f)
            buildBarracks(vb, -2.45f, -2.50f, bY, sY, tier, bannerRgb)
            reserve(-2.45f, -2.50f, 1.35f, 1.25f)
        }

        // Library / University / Research Lab
        if ("library" in imprSet) {
            handled.add("library")
            val (bY, sY) = localSurface(-1.85f, -1.35f, 1.15f, 0.95f)
            buildLibrary(vb, -1.85f, -1.35f, bY, sY, theme)
            reserve(-1.85f, -1.35f, 1.15f, 0.95f)
        }
        if ("university" in imprSet) {
            handled.add("university")
            val (bY, sY) = localSurface(-3.15f, -1.25f, 1.25f, 1.20f)
            buildUniversity(vb, -3.15f, -1.25f, bY, sY)
            reserve(-3.15f, -1.25f, 1.25f, 1.20f)
        }
        if ("research lab" in imprSet) {
            handled.add("research lab")
            val (bY, sY) = localSurface(-1.40f, -3.55f, 1.25f, 1.05f)
            buildResearchLab(vb, -1.40f, -3.55f, bY, sY)
            reserve(-1.40f, -3.55f, 1.25f, 1.05f)
        }

        // Religion & Culture (Temple, Amphitheater, Cathedral)
        if ("temple" in imprSet) {
            handled.add("temple")
            val (bY, sY) = localSurface(1.85f, -1.35f, 1.15f, 1.00f)
            buildTemple(vb, 1.85f, -1.35f, bY, sY, theme)
            reserve(1.85f, -1.35f, 1.15f, 1.00f)
        }
        val arenaName = takeIfPresent("amphitheater", "colosseum")
        if (arenaName != null) {
            val (bY, sY) = localSurface(2.75f, -2.55f, 1.50f, 1.50f)
            buildAmphitheater(vb, 2.75f, -2.55f, bY, sY)
            reserve(2.75f, -2.55f, 1.50f, 1.50f)
        }
        if ("cathedral" in imprSet) {
            handled.add("cathedral")
            val (bY, sY) = localSurface(1.50f, -3.55f, 1.35f, 1.15f)
            buildCathedral(vb, 1.50f, -3.55f, bY, sY)
            reserve(1.50f, -3.55f, 1.35f, 1.15f)
        }

        // Justice & Law
        if ("courthouse" in imprSet) {
            handled.add("courthouse")
            val (bY, sY) = localSurface(-1.35f, 1.85f, 1.15f, 1.05f)
            buildCourthouse(vb, -1.35f, 1.85f, bY, sY)
            reserve(-1.35f, 1.85f, 1.15f, 1.05f)
        }
        if ("police station" in imprSet) {
            handled.add("police station")
            val (bY, sY) = localSurface(-2.65f, 1.45f, 1.05f, 0.95f)
            buildPoliceStation(vb, -2.65f, 1.45f, bY, sY)
            reserve(-2.65f, 1.45f, 1.05f, 0.95f)
        }

        // Commerce & Trade
        if ("marketplace" in imprSet) {
            handled.add("marketplace")
            val (bY, sY) = localSurface(1.85f, 1.55f, 1.30f, 1.15f)
            buildMarketplace(vb, 1.85f, 1.55f, bY, sY)
            reserve(1.85f, 1.55f, 1.30f, 1.15f)
        }
        if ("bank" in imprSet) {
            handled.add("bank")
            val (bY, sY) = localSurface(3.25f, 1.35f, 1.20f, 1.10f)
            buildBank(vb, 3.25f, 1.35f, bY, sY)
            reserve(3.25f, 1.35f, 1.20f, 1.10f)
        }
        if ("stock exchange" in imprSet) {
            handled.add("stock exchange")
            val (bY, sY) = localSurface(2.65f, 2.85f, 1.25f, 1.20f)
            buildStockExchange(vb, 2.65f, 2.85f, bY, sY)
            reserve(2.65f, 2.85f, 1.25f, 1.20f)
        }

        // Food & Granary & Supermarket
        if ("granary" in imprSet) {
            handled.add("granary")
            val (bY, sY) = localSurface(1.35f, 2.85f, 1.10f, 0.95f)
            buildGranary(vb, 1.35f, 2.85f, bY, sY, theme)
            reserve(1.35f, 2.85f, 1.10f, 0.95f)
        }
        if ("supermarket" in imprSet) {
            handled.add("supermarket")
            val (bY, sY) = localSurface(3.45f, -1.10f, 1.15f, 1.05f)
            buildSupermarket(vb, 3.45f, -1.10f, bY, sY)
            reserve(3.45f, -1.10f, 1.15f, 1.05f)
        }

        // Industry & Power
        if ("factory" in imprSet) {
            handled.add("factory")
            val (bY, sY) = localSurface(-2.55f, 2.80f, 1.40f, 1.20f)
            buildFactory(vb, -2.55f, 2.80f, bY, sY, isMfgPlant = false)
            reserve(-2.55f, 2.80f, 1.40f, 1.20f)
        }
        if ("mfg. plant" in imprSet) {
            handled.add("mfg. plant")
            val (bY, sY) = localSurface(-1.25f, 3.35f, 1.35f, 1.15f)
            buildFactory(vb, -1.25f, 3.35f, bY, sY, isMfgPlant = true)
            reserve(-1.25f, 3.35f, 1.35f, 1.15f)
        }
        val powerName = takeIfPresent("solar plant", "nuclear plant", "hydro plant", "power plant")
        if (powerName != null) {
            val (bY, sY) = localSurface(-3.55f, 2.35f, 1.20f, 1.10f)
            buildPowerPlant(vb, -3.55f, 2.35f, bY, sY, powerName)
            reserve(-3.55f, 2.35f, 1.20f, 1.10f)
        }
        if ("recycling center" in imprSet) {
            handled.add("recycling center")
            val (bY, sY) = localSurface(1.20f, 3.70f, 1.05f, 0.90f)
            buildRecyclingCenter(vb, 1.20f, 3.70f, bY, sY)
            reserve(1.20f, 3.70f, 1.05f, 0.90f)
        }
        if ("mass transit" in imprSet) {
            handled.add("mass transit")
            val (bY, sY) = localSurface(0f, 1.85f, 1.15f, 0.90f)
            buildMassTransit(vb, 0f, 1.85f, bY, sY)
            reserve(0f, 1.85f, 1.15f, 0.90f)
        }
        if ("super highways" in imprSet) {
            handled.add("super highways")
            buildSteppedRoadAxis(4.55f, 0.72f, 0x374151)
        }

        // Maritime & Air
        val portName = takeIfPresent("port facility", "harbor", "offshore platform")
        if (portName != null) {
            val (bY, sY) = localSurface(3.55f, 3.55f, 1.35f, 1.35f)
            buildHarborOrPort(vb, 3.55f, 3.55f, bY, sY, portName == "port facility")
            reserve(3.55f, 3.55f, 1.35f, 1.35f)
        }
        if ("airport" in imprSet) {
            handled.add("airport")
            val (bY, sY) = localSurface(3.75f, 0.05f, 1.35f, 2.20f)
            buildAirport(vb, 3.75f, 0.05f, bY, sY)
            reserve(3.75f, 0.05f, 1.35f, 2.20f)
        }

        // Space Race parts & Apollo Program
        val spaceName = takeIfPresent("space module", "space component", "space structural", "apollo program")
        if (spaceName != null) {
            val (bY, sY) = localSurface(-2.75f, -3.65f, 1.15f, 1.10f)
            buildSpaceGantry(vb, -2.75f, -3.65f, bY, sY)
            reserve(-2.75f, -3.65f, 1.15f, 1.10f)
        }

        // Notable Great Wonders with bespoke voxel silhouettes
        if ("pyramids" in imprSet) {
            handled.add("pyramids")
            val px = if (canPlace(2.70f, -2.65f, 1.65f, 1.65f, 0.08f)) 2.70f else 2.95f
            val pz = if (canPlace(px, -2.65f, 1.65f, 1.65f, 0.08f)) -2.65f else -3.55f
            val (bY, sY) = localSurface(px, pz, 1.65f, 1.65f)
            buildPyramids(vb, px, pz, bY, sY)
            reserve(px, pz, 1.65f, 1.65f)
        }
        if ("eiffel tower" in imprSet) {
            handled.add("eiffel tower")
            val ex = if (canPlace(0f, 2.85f, 1.25f, 1.25f, 0.08f)) 0f else 2.20f
            val ez = if (ex == 0f) 2.85f else 3.65f
            val (bY, sY) = localSurface(ex, ez, 1.25f, 1.25f)
            buildEiffelTower(vb, ex, ez, bY, sY)
            reserve(ex, ez, 1.25f, 1.25f)
        }
        if ("statue of liberty" in imprSet) {
            handled.add("statue of liberty")
            val sx = if (canPlace(3.75f, 2.55f, 1.05f, 1.05f, 0.08f)) 3.75f else 2.15f
            val sz = if (sx == 3.75f) 2.55f else 3.75f
            val (bY, sY) = localSurface(sx, sz, 1.05f, 1.05f)
            buildStatueOfLiberty(vb, sx, sz, bY, sY)
            reserve(sx, sz, 1.05f, 1.05f)
        }
        if ("lighthouse" in imprSet) {
            handled.add("lighthouse")
            val lx = 3.80f
            val lz = if (canPlace(3.80f, -2.25f, 0.95f, 0.95f, 0.08f)) -2.25f else 3.70f
            val (bY, sY) = localSurface(lx, lz, 0.95f, 0.95f)
            buildLighthouse(vb, lx, lz, bY, sY)
            reserve(lx, lz, 0.95f, 0.95f)
        }
        if ("colossus" in imprSet) {
            handled.add("colossus")
            val cx = if (canPlace(2.55f, 3.75f, 1.00f, 1.00f, 0.08f)) 2.55f else 3.75f
            val cz = if (cx == 2.55f) 3.75f else -2.10f
            val (bY, sY) = localSurface(cx, cz, 1.00f, 1.00f)
            buildColossus(vb, cx, cz, bY, sY)
            reserve(cx, cz, 1.00f, 1.00f)
        }
        if ("hanging gardens" in imprSet) {
            handled.add("hanging gardens")
            val gx = if (canPlace(1.45f, -1.95f, 1.25f, 1.25f, 0.08f)) 1.45f else 3.75f
            val gz = if (gx == 1.45f) -1.95f else -3.55f
            val (bY, sY) = localSurface(gx, gz, 1.25f, 1.25f)
            buildHangingGardens(vb, gx, gz, bY, sY)
            reserve(gx, gz, 1.25f, 1.25f)
        }

        // Remaining improvements / wonders get distinctive civic or gilded monuments in free slots
        val fallbackMonumentSlots = listOf(
            -3.60f to -0.10f,
            3.60f to -0.10f,
            -0.10f to 3.60f,
            -2.15f to 0.15f,
            2.15f to -0.15f,
            -3.65f to -2.20f,
            3.65f to 2.20f,
            -2.20f to 3.65f
        )
        var extraSlotIdx = 0
        for (impr in imprSet) {
            if (impr in handled || impr in IGNORED_INFRA_KEYS) continue
            while (extraSlotIdx < fallbackMonumentSlots.size) {
                val (mx, mz) = fallbackMonumentSlots[extraSlotIdx++]
                if (canPlace(mx, mz, 0.95f, 0.95f, 0.08f)) {
                    val (bY, sY) = localSurface(mx, mz, 0.95f, 0.95f)
                    buildMonumentOrHall(vb, mx, mz, bY, sY, impr, bannerRgb)
                    reserve(mx, mz, 0.95f, 0.95f)
                    break
                }
            }
        }

        // 6. Residential & urban blocks whose count, density, and vertical stories depend directly on citySize
        val targetDwellings = when {
            safeSize <= 1 -> 2
            safeSize == 2 -> 3
            safeSize <= 4 -> safeSize + 2
            safeSize <= 8 -> safeSize + 4
            else -> min(18, safeSize + 5)
        }

        val residentialSlots = listOf(
            floatArrayOf(-1.60f, -1.65f, 1.00f, 0.90f),
            floatArrayOf(1.60f, -1.65f, 1.00f, 0.90f),
            floatArrayOf(-1.60f, 1.65f, 1.00f, 0.90f),
            floatArrayOf(1.60f, 1.65f, 1.00f, 0.90f),
            floatArrayOf(-2.90f, 0.00f, 1.05f, 0.95f),
            floatArrayOf(2.90f, 0.00f, 1.05f, 0.95f),
            floatArrayOf(0.00f, 2.65f, 1.05f, 0.95f),
            floatArrayOf(-2.85f, -1.55f, 0.98f, 0.92f),
            floatArrayOf(2.85f, -1.55f, 0.98f, 0.92f),
            floatArrayOf(-2.85f, 1.55f, 0.98f, 0.92f),
            floatArrayOf(2.85f, 1.55f, 0.98f, 0.92f),
            floatArrayOf(-1.45f, -3.20f, 0.98f, 0.92f),
            floatArrayOf(1.45f, -3.20f, 0.98f, 0.92f),
            floatArrayOf(-1.45f, 3.20f, 0.98f, 0.92f),
            floatArrayOf(1.45f, 3.20f, 0.98f, 0.92f),
            floatArrayOf(-3.55f, -3.15f, 0.96f, 0.92f),
            floatArrayOf(3.55f, -3.15f, 0.96f, 0.92f),
            floatArrayOf(-3.55f, 3.15f, 0.96f, 0.92f),
            floatArrayOf(3.55f, 3.15f, 0.96f, 0.92f),
            floatArrayOf(-3.80f, -1.05f, 0.88f, 0.86f),
            floatArrayOf(3.80f, -1.05f, 0.88f, 0.86f),
            floatArrayOf(-3.80f, 1.05f, 0.88f, 0.86f),
            floatArrayOf(3.80f, 1.05f, 0.88f, 0.86f)
        )

        var placedHouses = 0
        for (slot in residentialSlots) {
            if (placedHouses >= targetDwellings) break
            val hx = slot[0]
            val hz = slot[1]
            val hw = slot[2]
            val hd = slot[3]
            if (!canPlace(hx, hz, hw, hd, pad = 0.08f)) continue
            val (bY, sY) = localSurface(hx, hz, hw + 0.08f, hd + 0.08f)
            buildUrbanDwelling(
                vb = vb,
                cx = hx,
                cz = hz,
                baseY = bY,
                skirtBottom = sY,
                w = hw,
                d = hd,
                citySize = safeSize,
                variant = placedHouses,
                rotated = (placedHouses % 2 == 1),
                theme = theme,
                rng = rng
            )
            reserve(hx, hz, hw, hd)
            placedHouses++
        }
        return plazaBaseY
    }

    private fun buildUrbanDwelling(
        vb: VoxelBuilder,
        cx: Float,
        cz: Float,
        baseY: Float,
        skirtBottom: Float,
        w: Float,
        d: Float,
        citySize: Int,
        variant: Int,
        rotated: Boolean,
        theme: CityArchitectureTheme,
        rng: DeterministicRng
    ) {
        // Foundation plinth down to skirtBottom so buildings sit firmly even on hillsides
        val foundH = baseY - skirtBottom
        if (foundH > 0.01f) {
            vb.addBox(cx, skirtBottom + foundH * 0.5f, cz, w + 0.08f, foundH, d + 0.08f, 0x7c8288)
        }

        val wallPalette = when (theme) {
            CityArchitectureTheme.DESERT -> intArrayOf(0xe7d2ac, 0xdcc094, 0xebd9b8, 0xcfae82)
            CityArchitectureTheme.COLD -> intArrayOf(0xcfd8dc, 0xb0bec5, 0xd7ccc8, 0xa8b5bd)
            CityArchitectureTheme.STANDARD -> when {
                citySize <= 3 -> intArrayOf(0xdfd3bf, 0xd5c5ad, 0xe8dfd0, 0xc8b89e)
                citySize <= 7 -> intArrayOf(0xefe9de, 0xe4d7c5, 0xc58d6d, 0xd6c7b2)
                else -> intArrayOf(0x9e5a47, 0xd6c3a5, 0x78909c, 0xbcaaa4)
            }
        }
        val roofPalette = when (theme) {
            CityArchitectureTheme.DESERT -> intArrayOf(0xc66b3d, 0xb85c32, 0xd98a4e)
            CityArchitectureTheme.COLD -> intArrayOf(0x37474f, 0x455a64, 0x546e7a)
            CityArchitectureTheme.STANDARD -> when {
                citySize <= 2 -> intArrayOf(0xc4a253, 0xb58f44, 0x8d6e63)
                citySize <= 7 -> intArrayOf(0xa94438, 0xb86b35, 0x455a64, 0x5d4037)
                else -> intArrayOf(0x455a64, 0x546e7a, 0x7d4435, 0x607d8b)
            }
        }

        val wallCol = wallPalette[variant % wallPalette.size]
        val roofCol = roofPalette[(variant + rng.nextInt(3)) % roofPalette.size]
        val trimCol = if (theme == CityArchitectureTheme.DESERT) 0x8d6e63 else 0x4e342e

        if (citySize <= 2) {
            // Small ancient cottages / huts
            val h = 0.42f + (variant % 2) * 0.12f
            VoxelTerrainBuilders.addPitchedBuilding(vb, cx, baseY, cz, w * 0.86f, h, d * 0.86f, wallCol, roofCol, trimCol, rotated)
        } else if (citySize <= 5) {
            // Town houses (1-2 stories)
            val h = 0.62f + (variant % 3) * 0.14f
            VoxelTerrainBuilders.addPitchedBuilding(vb, cx, baseY, cz, w * 0.92f, h, d * 0.92f, wallCol, roofCol, trimCol, rotated)
        } else if (citySize <= 9) {
            // Masonry mid-rises & townhouses
            val stories = 2 + (variant % 2)
            val h = stories * 0.42f
            if (variant % 3 == 0) {
                addFlatMidRise(vb, cx, baseY, cz, w * 0.94f, h, d * 0.94f, wallCol, roofCol, 0xcfd8dc)
            } else {
                VoxelTerrainBuilders.addPitchedBuilding(vb, cx, baseY, cz, w * 0.94f, h, d * 0.94f, wallCol, roofCol, trimCol, rotated)
            }
        } else {
            // Metropolis: dense taller stone/brick/glass blocks scaling cleanly with size
            val extraFloors = ((citySize - 8) / 3).coerceIn(0, 3)
            val h = 1.15f + (variant % 3) * 0.36f + extraFloors * 0.32f
            val winCol = if (wallCol == 0x78909c) 0xb3e5fc else 0xeceff1
            addFlatMidRise(vb, cx, baseY, cz, w * 0.96f, h, d * 0.96f, wallCol, roofCol, winCol, addPenthouse = (variant % 3 == 0))
        }
    }

    private fun addFlatMidRise(
        vb: VoxelBuilder,
        cx: Float,
        baseY: Float,
        cz: Float,
        w: Float,
        h: Float,
        d: Float,
        wallCol: Int,
        roofCol: Int,
        winCol: Int,
        addPenthouse: Boolean = false
    ) {
        vb.addBox(cx, baseY + h * 0.5f, cz, w, h, d, wallCol)
        vb.addBox(cx, baseY + h + 0.05f, cz, w + 0.06f, 0.10f, d + 0.06f, roofCol)
        val floors = max(1, (h / 0.38f).toInt())
        for (f in 0 until floors) {
            val wy = baseY + 0.24f + f * 0.36f
            if (wy < baseY + h - 0.10f) {
                vb.addBox(cx, wy, cz, w + 0.03f, 0.14f, d * 0.72f, winCol)
                vb.addBox(cx, wy, cz, w * 0.72f, 0.14f, d + 0.03f, winCol)
            }
        }
        if (addPenthouse) {
            vb.addBox(cx, baseY + h + 0.22f, cz, w * 0.54f, 0.24f, d * 0.54f, roofCol)
        }
    }

    private fun buildCivicHall(
        vb: VoxelBuilder,
        cx: Float,
        cz: Float,
        baseY: Float,
        skirtBottom: Float,
        citySize: Int,
        theme: CityArchitectureTheme,
        bannerRgb: Int
    ) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.45f, fH, 1.15f, 0x8d959e)
        val wallCol = when (theme) {
            CityArchitectureTheme.DESERT -> 0xe6cfa4
            CityArchitectureTheme.COLD -> 0xcfd8dc
            CityArchitectureTheme.STANDARD -> 0xefe7d6
        }
        val roofCol = when (theme) {
            CityArchitectureTheme.DESERT -> 0xb85a32
            CityArchitectureTheme.COLD -> 0x37474f
            CityArchitectureTheme.STANDARD -> if (citySize >= 6) 0x455a64 else 0xa94438
        }
        val h = if (citySize >= 6) 1.10f else 0.78f
        VoxelTerrainBuilders.addPitchedBuilding(vb, cx, baseY, cz, 1.32f, h, 1.02f, wallCol, roofCol, bannerRgb, false)
        if (citySize >= 4) {
            vb.addBox(cx, baseY + h + 0.45f, cz, 0.34f, 0.65f, 0.34f, wallCol)
            vb.addBox(cx, baseY + h + 0.88f, cz, 0.42f, 0.24f, 0.42f, roofCol)
        }
    }

    private fun buildPalace(
        vb: VoxelBuilder,
        cx: Float,
        cz: Float,
        baseY: Float,
        skirtBottom: Float,
        theme: CityArchitectureTheme,
        bannerRgb: Int
    ) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 2.35f, fH, 1.65f, 0xd6ccb8)
        val marble = if (theme == CityArchitectureTheme.DESERT) 0xeee0c4 else 0xf5efe4
        // Flanking wings
        vb.addBox(cx - 0.78f, baseY + 0.55f, cz, 0.62f, 1.10f, 1.15f, marble)
        vb.addBox(cx + 0.78f, baseY + 0.55f, cz, 0.62f, 1.10f, 1.15f, marble)
        vb.addBox(cx - 0.78f, baseY + 1.16f, cz, 0.70f, 0.14f, 1.24f, 0xc04832)
        vb.addBox(cx + 0.78f, baseY + 1.16f, cz, 0.70f, 0.14f, 1.24f, 0xc04832)
        // Central grand rotunda & portico
        vb.addBox(cx, baseY + 0.72f, cz, 1.10f, 1.44f, 1.32f, marble)
        vb.addBox(cx, baseY + 1.54f, cz, 0.86f, 0.24f, 0.86f, 0xfbc02d)
        vb.addBox(cx, baseY + 1.84f, cz, 0.64f, 0.38f, 0.64f, 0xd4a024)
        vb.addBox(cx, baseY + 2.28f, cz, 0.08f, 0.55f, 0.08f, 0xfbc02d)
        vb.addBox(cx + 0.24f, baseY + 2.38f, cz, 0.42f, 0.24f, 0.05f, bannerRgb)
        // Front columns
        for (px in arrayOf(-0.42f, -0.14f, 0.14f, 0.42f)) {
            vb.addBox(cx + px, baseY + 0.56f, cz + 0.72f, 0.11f, 1.12f, 0.11f, 0xffffff)
        }
    }

    private fun buildEcclesiasticalPalace(
        vb: VoxelBuilder,
        cx: Float,
        cz: Float,
        baseY: Float,
        skirtBottom: Float,
        bannerRgb: Int
    ) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 2.10f, fH, 1.50f, 0xc8c0b4)
        vb.addBox(cx, baseY + 0.65f, cz, 1.80f, 1.30f, 1.20f, 0xeae2d3)
        vb.addBox(cx, baseY + 1.42f, cz, 1.00f, 0.30f, 1.00f, 0x37474f)
        vb.addBox(cx, baseY + 1.76f, cz, 0.72f, 0.42f, 0.72f, 0xfbc02d)
        vb.addBox(cx, baseY + 2.18f, cz, 0.10f, 0.50f, 0.10f, 0xfbc02d)
        vb.addBox(cx + 0.20f, baseY + 2.28f, cz, 0.36f, 0.22f, 0.05f, bannerRgb)
    }

    private fun buildCityWalls(
        vb: VoxelBuilder,
        heights: FloatArray,
        fallbackBaseY: Float,
        isGreatWall: Boolean,
        theme: CityArchitectureTheme,
        bannerRgb: Int
    ) {
        val wallCol = when {
            isGreatWall -> 0xd4be92
            theme == CityArchitectureTheme.DESERT -> 0xd6b888
            else -> 0x7c838b
        }
        val trimCol = if (isGreatWall) 0xd4a024 else 0x5c636b
        val wallH = if (isGreatWall) 1.15f else 0.92f
        val edge = 4.46f

        fun addWallSegment(cx: Float, cz: Float, sx: Float, sz: Float) {
            val (minH, maxH) = VoxelTerrainBuilders.surfaceHeightRange(heights, cx, cz, sx, sz, fallbackBaseY)
            val bot = minH - 0.14f
            val top = maxH + 0.01f + wallH
            val h = top - bot
            vb.addBox(cx, bot + h * 0.5f, cz, sx, h, sz, wallCol)
            vb.addBox(cx, top + 0.05f, cz, sx + 0.04f, 0.10f, sz + 0.04f, trimCol)
        }

        // 4 curtain walls split into terrain-hugging segments around N/S/E/W road gates
        val segOffsets = floatArrayOf(-3.72f, -2.90f, -2.08f, -1.28f, 1.28f, 2.08f, 2.90f, 3.72f)
        for (sign in arrayOf(-1f, 1f)) {
            for (pos in segOffsets) {
                addWallSegment(pos, sign * edge, 0.84f, 0.40f)
                addWallSegment(sign * edge, pos, 0.40f, 0.84f)
            }
        }
        // 4 Gatehouse arches along axes
        for (sign in arrayOf(-1f, 1f)) {
            val (zMin, zMax) = VoxelTerrainBuilders.surfaceHeightRange(heights, 0f, sign * edge, 1.85f, 0.54f, fallbackBaseY)
            val zTop = zMax + 0.01f + wallH
            val zPierH = zTop - (zMin - 0.14f)
            vb.addBox(-0.74f, (zMin - 0.14f) + zPierH * 0.5f, sign * edge, 0.36f, zPierH, 0.50f, wallCol)
            vb.addBox(0.74f, (zMin - 0.14f) + zPierH * 0.5f, sign * edge, 0.36f, zPierH, 0.50f, wallCol)
            vb.addBox(0f, zTop + 0.08f, sign * edge, 1.85f, 0.34f, 0.54f, trimCol)

            val (xMin, xMax) = VoxelTerrainBuilders.surfaceHeightRange(heights, sign * edge, 0f, 0.54f, 1.85f, fallbackBaseY)
            val xTop = xMax + 0.01f + wallH
            val xPierH = xTop - (xMin - 0.14f)
            vb.addBox(sign * edge, (xMin - 0.14f) + xPierH * 0.5f, -0.74f, 0.50f, xPierH, 0.36f, wallCol)
            vb.addBox(sign * edge, (xMin - 0.14f) + xPierH * 0.5f, 0.74f, 0.50f, xPierH, 0.36f, wallCol)
            vb.addBox(sign * edge, xTop + 0.08f, 0f, 0.54f, 0.34f, 1.85f, trimCol)
        }
        // 4 Corner bastions
        for (tx in arrayOf(-edge, edge)) {
            for (tz in arrayOf(-edge, edge)) {
                val (cMin, cMax) = VoxelTerrainBuilders.surfaceHeightRange(heights, tx, tz, 0.94f, 0.94f, fallbackBaseY)
                val cBase = cMax + 0.01f
                val cBot = min(cMin - 0.14f, cBase - 0.16f)
                val towerH = (cBase - cBot) + wallH + 0.48f
                vb.addBox(tx, cBot + towerH * 0.5f, tz, 0.82f, towerH, 0.82f, wallCol)
                vb.addBox(tx, cBase + wallH + 0.56f, tz, 0.94f, 0.18f, 0.94f, trimCol)
                vb.addBox(tx, cBase + wallH + 0.78f, tz, 0.44f, 0.24f, 0.44f, bannerRgb)
            }
        }
    }

    private fun buildAqueduct(vb: VoxelBuilder, heights: FloatArray, fallbackBaseY: Float) {
        val x = -4.08f
        val col = 0xcbbba0
        val (_, spanMax) = VoxelTerrainBuilders.surfaceHeightRange(heights, x, 0f, 0.60f, 6.2f, fallbackBaseY)
        val deckY = spanMax + 1.18f
        var z = -2.8f
        while (z <= 2.85f) {
            val (pMin, _) = VoxelTerrainBuilders.surfaceHeightRange(heights, x, z, 0.50f, 0.46f, fallbackBaseY)
            val pierBot = pMin - 0.14f
            val pierH = deckY - pierBot
            vb.addBox(x, pierBot + pierH * 0.5f, z, 0.48f, pierH, 0.44f, col)
            z += 1.12f
        }
        vb.addBox(x, deckY, 0f, 0.58f, 0.22f, 6.2f, col)
        vb.addBox(x, deckY + 0.14f, 0f, 0.34f, 0.12f, 6.1f, 0x29b6f6, transparent = true, opacity = 0.82f)
    }

    private fun buildSewerSystem(vb: VoxelBuilder, baseY: Float, skirtBottom: Float) {
        val cx = 0f; val cz = 3.65f
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.10f, fH, 0.90f, 0x607d8b)
        vb.addBox(cx, baseY + 0.22f, cz, 0.96f, 0.44f, 0.80f, 0x78909c)
        vb.addBox(cx, baseY + 0.30f, cz, 0.62f, 0.34f, 0.52f, 0x1ca3ec, transparent = true, opacity = 0.80f)
    }

    private fun buildBarracks(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float, tier: Int, bannerRgb: Int) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.30f, fH, 1.20f, 0x70767d)
        val wallCol = when (tier) {
            3 -> 0x546e7a
            2 -> 0x8d6e63
            else -> 0x8b9199
        }
        val h = 0.78f + (tier - 1) * 0.24f
        vb.addBox(cx, baseY + h * 0.5f, cz, 1.16f, h, 1.06f, wallCol)
        vb.addBox(cx, baseY + h + 0.10f, cz, 1.26f, 0.20f, 1.16f, 0x37474f)
        vb.addBox(cx + 0.35f, baseY + h + 0.55f, cz - 0.30f, 0.07f, 0.70f, 0.07f, 0x4e342e)
        vb.addBox(cx + 0.55f, baseY + h + 0.75f, cz - 0.30f, 0.38f, 0.22f, 0.05f, bannerRgb)
    }

    private fun buildLibrary(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float, theme: CityArchitectureTheme) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.10f, fH, 0.90f, 0xbdbdbd)
        val wall = if (theme == CityArchitectureTheme.DESERT) 0xe6d4b2 else 0xf2ece1
        VoxelTerrainBuilders.addPitchedBuilding(vb, cx, baseY, cz, 1.00f, 0.72f, 0.82f, wall, 0x1e88e5, 0x546e7a, false)
        vb.addBox(cx - 0.34f, baseY + 0.36f, cz + 0.44f, 0.10f, 0.72f, 0.10f, 0xffffff)
        vb.addBox(cx + 0.34f, baseY + 0.36f, cz + 0.44f, 0.10f, 0.72f, 0.10f, 0xffffff)
    }

    private fun buildUniversity(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.20f, fH, 1.15f, 0x9aa3ab)
        VoxelTerrainBuilders.addPitchedBuilding(vb, cx, baseY, cz, 1.12f, 0.85f, 1.02f, 0xb85d43, 0x263238, 0xefe9de, true)
        vb.addBox(cx - 0.28f, baseY + 1.22f, cz - 0.24f, 0.34f, 0.85f, 0.34f, 0xa84d34)
        vb.addBox(cx - 0.28f, baseY + 1.76f, cz - 0.24f, 0.40f, 0.30f, 0.40f, 0x1565c0)
        vb.addBox(cx - 0.28f, baseY + 1.98f, cz - 0.24f, 0.16f, 0.24f, 0.16f, 0xfbc02d)
    }

    private fun buildResearchLab(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.20f, fH, 1.00f, 0x90a4ae)
        vb.addBox(cx, baseY + 0.48f, cz, 1.10f, 0.96f, 0.90f, 0xeceff1)
        vb.addBox(cx, baseY + 1.08f, cz, 0.62f, 0.28f, 0.62f, 0x00acc1)
        vb.addBox(cx, baseY + 1.45f, cz, 0.06f, 0.52f, 0.06f, 0x455a64)
    }

    private fun buildTemple(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float, theme: CityArchitectureTheme) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.12f, fH, 0.98f, 0xd8ccb8)
        val col = if (theme == CityArchitectureTheme.DESERT) 0xead7b5 else 0xf5f0e6
        vb.addBox(cx, baseY + 0.10f, cz, 1.06f, 0.20f, 0.92f, 0xdfd4c0)
        vb.addBox(cx, baseY + 0.52f, cz, 0.68f, 0.66f, 0.62f, col)
        for (ox in arrayOf(-0.40f, 0f, 0.40f)) {
            vb.addBox(cx + ox, baseY + 0.52f, cz + 0.36f, 0.10f, 0.66f, 0.10f, 0xffffff)
            vb.addBox(cx + ox, baseY + 0.52f, cz - 0.36f, 0.10f, 0.66f, 0.10f, 0xffffff)
        }
        vb.addBox(cx, baseY + 0.94f, cz, 1.02f, 0.18f, 0.90f, 0xc04832)
        vb.addBox(cx, baseY + 1.10f, cz, 0.68f, 0.16f, 0.60f, 0xb33f2b)
    }

    private fun buildAmphitheater(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.46f, fH, 1.46f, 0xd4c3a3)
        for (ring in 0 until 2) {
            val rad = 0.64f - ring * 0.18f
            val h = 0.68f - ring * 0.24f
            for (a in 0 until 12) {
                val ang = (a / 12f) * PI.toFloat() * 2f
                vb.addBox(
                    cx + cos(ang) * rad,
                    baseY + h * 0.5f,
                    cz + sin(ang) * rad,
                    0.26f, h, 0.26f,
                    if (ring == 0) 0xe6d5b4 else 0xcbb690
                )
            }
        }
        vb.addBox(cx, baseY + 0.04f, cz, 0.72f, 0.08f, 0.72f, 0xe2c38d)
    }

    private fun buildCathedral(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.32f, fH, 1.12f, 0xbcb5aa)
        vb.addBox(cx, baseY + 0.60f, cz, 1.12f, 1.20f, 0.88f, 0xeae4da)
        vb.addBox(cx, baseY + 1.30f, cz, 1.18f, 0.24f, 0.74f, 0x37474f)
        // Twin Gothic spires
        for (sx in arrayOf(-0.38f, 0.38f)) {
            vb.addBox(cx + sx, baseY + 1.05f, cz + 0.34f, 0.32f, 2.10f, 0.32f, 0xdfd8cd)
            vb.addBox(cx + sx, baseY + 2.34f, cz + 0.34f, 0.22f, 0.54f, 0.22f, 0x455a64)
            vb.addBox(cx + sx, baseY + 2.74f, cz + 0.34f, 0.08f, 0.32f, 0.08f, 0xfbc02d)
        }
    }

    private fun buildCourthouse(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.12f, fH, 1.00f, 0xb0bec5)
        vb.addBox(cx, baseY + 0.50f, cz, 1.00f, 1.00f, 0.88f, 0xf2eee6)
        vb.addBox(cx, baseY + 1.12f, cz, 1.06f, 0.24f, 0.94f, 0x546e7a)
        vb.addBox(cx, baseY + 1.36f, cz, 0.48f, 0.26f, 0.48f, 0xd4a024)
    }

    private fun buildPoliceStation(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.00f, fH, 0.90f, 0x78909c)
        vb.addBox(cx, baseY + 0.46f, cz, 0.92f, 0.92f, 0.82f, 0x546e7a)
        vb.addBox(cx, baseY + 0.96f, cz, 0.96f, 0.12f, 0.86f, 0x263238)
        vb.addBox(cx, baseY + 1.12f, cz, 0.24f, 0.20f, 0.24f, 0x1e88e5)
    }

    private fun buildMarketplace(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.26f, fH, 1.10f, 0xc8b28e)
        val stalls = arrayOf(
            Triple(0xc62828, -0.32f, -0.26f),
            Triple(0x1565c0, 0.32f, -0.26f),
            Triple(0xf9a825, -0.32f, 0.26f),
            Triple(0x2e7d32, 0.32f, 0.26f)
        )
        for ((col, dx, dz) in stalls) {
            vb.addBox(cx + dx, baseY + 0.22f, cz + dz, 0.48f, 0.44f, 0.42f, 0x8d6e63)
            vb.addBox(cx + dx, baseY + 0.49f, cz + dz, 0.54f, 0.12f, 0.48f, col)
        }
    }

    private fun buildBank(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.16f, fH, 1.06f, 0xb0bec5)
        vb.addBox(cx, baseY + 0.56f, cz, 1.04f, 1.12f, 0.94f, 0xeae6df)
        vb.addBox(cx, baseY + 1.24f, cz, 0.72f, 0.28f, 0.72f, 0x2e7d32)
        vb.addBox(cx, baseY + 1.46f, cz, 0.42f, 0.22f, 0.42f, 0xfbc02d)
    }

    private fun buildStockExchange(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.20f, fH, 1.15f, 0x78909c)
        addFlatMidRise(vb, cx, baseY, cz, 1.08f, 1.85f, 1.00f, 0xc8b99e, 0x37474f, 0xb3e5fc, addPenthouse = true)
        vb.addBox(cx, baseY + 2.30f, cz, 0.24f, 0.44f, 0.24f, 0xfbc02d)
    }

    private fun buildGranary(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float, theme: CityArchitectureTheme) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.08f, fH, 0.92f, 0xa89272)
        val siloCol = if (theme == CityArchitectureTheme.DESERT) 0xdcc094 else 0xcfb792
        for (sx in arrayOf(-0.24f, 0.24f)) {
            vb.addBox(cx + sx, baseY + 0.58f, cz, 0.44f, 1.16f, 0.44f, siloCol)
            vb.addBox(cx + sx, baseY + 1.26f, cz, 0.50f, 0.20f, 0.50f, 0xb73a32)
            vb.addBox(cx + sx, baseY + 1.42f, cz, 0.26f, 0.16f, 0.26f, 0x992d26)
        }
    }

    private fun buildSupermarket(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.12f, fH, 1.00f, 0x90a4ae)
        vb.addBox(cx, baseY + 0.36f, cz, 1.02f, 0.72f, 0.90f, 0xf5f5f5)
        vb.addBox(cx, baseY + 0.78f, cz, 1.08f, 0.14f, 0.96f, 0x2e7d32)
        vb.addBox(cx, baseY + 0.48f, cz + 0.48f, 0.88f, 0.14f, 0.16f, 0xd32f2f)
    }

    private fun buildFactory(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float, isMfgPlant: Boolean) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.34f, fH, 1.15f, 0x607d8b)
        val brick = if (isMfgPlant) 0x78909c else 0x8d4b3b
        vb.addBox(cx, baseY + 0.48f, cz, 1.24f, 0.96f, 1.04f, brick)
        vb.addBox(cx - 0.24f, baseY + 1.06f, cz, 0.48f, 0.22f, 1.02f, 0x37474f)
        vb.addBox(cx + 0.28f, baseY + 1.06f, cz, 0.48f, 0.22f, 1.02f, 0x455a64)
        // Smokestacks
        vb.addBox(cx - 0.42f, baseY + 1.25f, cz - 0.34f, 0.24f, 1.65f, 0.24f, 0x5d4037)
        vb.addBox(cx - 0.42f, baseY + 2.08f, cz - 0.34f, 0.28f, 0.14f, 0.28f, 0x212121)
        if (isMfgPlant) {
            vb.addBox(cx + 0.38f, baseY + 1.35f, cz - 0.34f, 0.24f, 1.85f, 0.24f, 0x5d4037)
            vb.addBox(cx + 0.38f, baseY + 2.28f, cz - 0.34f, 0.28f, 0.14f, 0.28f, 0x212121)
        }
    }

    private fun buildPowerPlant(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float, name: String) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.16f, fH, 1.06f, 0x607d8b)
        when {
            "nuclear" in name -> {
                // Iconic cooling tower + containment dome
                vb.addBox(cx - 0.22f, baseY + 0.46f, cz, 0.56f, 0.92f, 0.56f, 0xeceff1)
                vb.addBox(cx - 0.22f, baseY + 1.18f, cz, 0.42f, 0.52f, 0.42f, 0xcfd8dc)
                vb.addBox(cx - 0.22f, baseY + 1.56f, cz, 0.48f, 0.24f, 0.48f, 0xeceff1)
                vb.addBox(cx + 0.32f, baseY + 0.36f, cz, 0.44f, 0.72f, 0.44f, 0x90a4ae)
            }
            "solar" in name -> {
                vb.addBox(cx, baseY + 0.14f, cz, 1.04f, 0.28f, 0.94f, 0xcfd8dc)
                vb.addBox(cx, baseY + 0.38f, cz - 0.20f, 0.92f, 0.22f, 0.34f, 0x1565c0)
                vb.addBox(cx, baseY + 0.38f, cz + 0.20f, 0.92f, 0.22f, 0.34f, 0x1976d2)
            }
            "hydro" in name -> {
                vb.addBox(cx, baseY + 0.42f, cz, 1.04f, 0.84f, 0.88f, 0x90a4ae)
                vb.addBox(cx, baseY + 0.26f, cz + 0.46f, 0.62f, 0.48f, 0.14f, 0x29b6f6, transparent = true, opacity = 0.82f)
            }
            else -> {
                vb.addBox(cx, baseY + 0.40f, cz, 1.00f, 0.80f, 0.88f, 0x78909c)
                vb.addBox(cx + 0.30f, baseY + 1.05f, cz - 0.24f, 0.24f, 1.30f, 0.24f, 0x455a64)
            }
        }
    }

    private fun buildRecyclingCenter(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.00f, fH, 0.86f, 0x78909c)
        vb.addBox(cx, baseY + 0.34f, cz, 0.92f, 0.68f, 0.78f, 0x2e7d32)
        vb.addBox(cx - 0.22f, baseY + 0.76f, cz, 0.32f, 0.22f, 0.32f, 0x8bc34a)
        vb.addBox(cx + 0.22f, baseY + 0.76f, cz, 0.32f, 0.22f, 0.32f, 0x00acc1)
    }

    private fun buildMassTransit(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.10f, fH, 0.86f, 0x546e7a)
        vb.addBox(cx, baseY + 0.32f, cz, 1.00f, 0.54f, 0.74f, 0xcfd8dc)
        vb.addBox(cx, baseY + 0.64f, cz, 1.06f, 0.14f, 0.80f, 0x00acc1)
    }

    private fun buildHarborOrPort(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float, isPortFacility: Boolean) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.30f, fH, 1.30f, 0x78909c)
        // Timber pier + cargo crates + red/yellow crane
        vb.addBox(cx, baseY + 0.10f, cz, 1.24f, 0.20f, 1.24f, 0x8d6e63)
        vb.addBox(cx - 0.30f, baseY + 0.44f, cz - 0.30f, 0.52f, 0.48f, 0.52f, if (isPortFacility) 0x1565c0 else 0xb73a32)
        vb.addBox(cx + 0.30f, baseY + 0.85f, cz + 0.28f, 0.18f, 1.30f, 0.18f, 0xf9a825)
        vb.addBox(cx + 0.08f, baseY + 1.44f, cz + 0.28f, 0.78f, 0.16f, 0.16f, 0xfbc02d)
    }

    private fun buildAirport(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.30f, fH, 2.15f, 0x455a64)
        vb.addBox(cx + 0.22f, baseY + 0.04f, cz, 0.62f, 0.08f, 2.05f, 0x263238)
        vb.addBox(cx + 0.22f, baseY + 0.09f, cz - 0.6f, 0.08f, 0.03f, 0.36f, 0xf5f5f5)
        vb.addBox(cx + 0.22f, baseY + 0.09f, cz, 0.08f, 0.03f, 0.36f, 0xf5f5f5)
        vb.addBox(cx + 0.22f, baseY + 0.09f, cz + 0.6f, 0.08f, 0.03f, 0.36f, 0xf5f5f5)
        // Control tower
        vb.addBox(cx - 0.35f, baseY + 0.68f, cz - 0.45f, 0.34f, 1.36f, 0.34f, 0xeceff1)
        vb.addBox(cx - 0.35f, baseY + 1.44f, cz - 0.45f, 0.48f, 0.28f, 0.48f, 0x4dd0e1)
    }

    private fun buildCoastalDefense(vb: VoxelBuilder, baseY: Float, skirtBottom: Float) {
        val cx = -3.55f; val cz = 3.65f
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.10f, fH, 1.00f, 0x607d8b)
        vb.addBox(cx, baseY + 0.40f, cz, 0.98f, 0.80f, 0.88f, 0x78909c)
        vb.addBox(cx - 0.16f, baseY + 0.88f, cz + 0.22f, 0.16f, 0.16f, 0.64f, 0x263238)
        vb.addBox(cx + 0.16f, baseY + 0.88f, cz + 0.22f, 0.16f, 0.16f, 0.64f, 0x263238)
    }

    private fun buildSamBattery(vb: VoxelBuilder, baseY: Float, skirtBottom: Float) {
        val cx = -3.65f; val cz = -3.65f
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.00f, fH, 1.00f, 0x546e7a)
        vb.addBox(cx, baseY + 0.22f, cz, 0.90f, 0.44f, 0.90f, 0x4e6b3a)
        vb.addBox(cx - 0.18f, baseY + 0.68f, cz, 0.14f, 0.68f, 0.22f, 0xeceff1)
        vb.addBox(cx + 0.18f, baseY + 0.68f, cz, 0.14f, 0.68f, 0.22f, 0xeceff1)
    }

    private fun buildSdiDefense(vb: VoxelBuilder, baseY: Float, skirtBottom: Float) {
        val cx = 3.65f; val cz = -3.65f
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.00f, fH, 1.00f, 0x78909c)
        vb.addBox(cx, baseY + 0.34f, cz, 0.86f, 0.68f, 0.86f, 0xeceff1)
        vb.addBox(cx, baseY + 0.82f, cz, 0.54f, 0.34f, 0.54f, 0x00acc1)
        vb.addBox(cx, baseY + 1.15f, cz, 0.08f, 0.45f, 0.08f, 0xfbc02d)
    }

    private fun buildSpaceGantry(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.12f, fH, 1.06f, 0x455a64)
        vb.addBox(cx - 0.26f, baseY + 1.40f, cz, 0.22f, 2.80f, 0.22f, 0xd32f2f)
        vb.addBox(cx + 0.14f, baseY + 1.25f, cz, 0.36f, 2.50f, 0.36f, 0xf5f5f5)
        vb.addBox(cx + 0.14f, baseY + 2.68f, cz, 0.20f, 0.44f, 0.20f, 0x263238)
    }

    private fun buildPyramids(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.60f, fH, 1.60f, 0xd5ba84)
        val steps = 5
        for (i in 0 until steps) {
            val w = 1.52f - i * 0.28f
            vb.addBox(cx, baseY + 0.16f + i * 0.30f, cz, w, 0.30f, w, if (i == steps - 1) 0xfbc02d else 0xe6c88a)
        }
    }

    private fun buildEiffelTower(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.20f, fH, 1.20f, 0x689f38)
        for (lx in arrayOf(-0.34f, 0.34f)) {
            for (lz in arrayOf(-0.34f, 0.34f)) {
                vb.addBox(cx + lx, baseY + 0.55f, cz + lz, 0.22f, 1.10f, 0.22f, 0x4e342e)
            }
        }
        vb.addBox(cx, baseY + 1.15f, cz, 0.90f, 0.18f, 0.90f, 0x5d4037)
        vb.addBox(cx, baseY + 1.85f, cz, 0.46f, 1.25f, 0.46f, 0x4e342e)
        vb.addBox(cx, baseY + 2.85f, cz, 0.22f, 0.95f, 0.22f, 0x3e2723)
        vb.addBox(cx, baseY + 3.55f, cz, 0.08f, 0.55f, 0.08f, 0xfbc02d)
    }

    private fun buildStatueOfLiberty(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.00f, fH, 1.00f, 0x78909c)
        vb.addBox(cx, baseY + 0.52f, cz, 0.76f, 1.04f, 0.76f, 0xb0bec5)
        vb.addBox(cx, baseY + 1.52f, cz, 0.42f, 1.05f, 0.42f, 0x4db6ac)
        vb.addBox(cx, baseY + 2.18f, cz, 0.28f, 0.28f, 0.28f, 0x80cbc4)
        vb.addBox(cx + 0.26f, baseY + 2.28f, cz, 0.12f, 0.72f, 0.12f, 0x4db6ac)
        vb.addBox(cx + 0.26f, baseY + 2.72f, cz, 0.20f, 0.22f, 0.20f, 0xfdd835)
    }

    private fun buildLighthouse(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 0.92f, fH, 0.92f, 0x78909c)
        vb.addBox(cx, baseY + 0.48f, cz, 0.52f, 0.96f, 0.52f, 0xf5f5f5)
        vb.addBox(cx, baseY + 1.24f, cz, 0.44f, 0.60f, 0.44f, 0xd32f2f)
        vb.addBox(cx, baseY + 1.72f, cz, 0.36f, 0.42f, 0.36f, 0xf5f5f5)
        vb.addBox(cx, baseY + 2.08f, cz, 0.44f, 0.32f, 0.44f, 0xfdd835)
        vb.addBox(cx, baseY + 2.34f, cz, 0.34f, 0.22f, 0.34f, 0x263238)
    }

    private fun buildColossus(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 0.96f, fH, 0.96f, 0xc8b28e)
        vb.addBox(cx - 0.20f, baseY + 0.52f, cz, 0.22f, 1.04f, 0.24f, 0xcd9a3a)
        vb.addBox(cx + 0.20f, baseY + 0.52f, cz, 0.22f, 1.04f, 0.24f, 0xcd9a3a)
        vb.addBox(cx, baseY + 1.38f, cz, 0.56f, 0.72f, 0.36f, 0xd4a540)
        vb.addBox(cx, baseY + 1.94f, cz, 0.32f, 0.38f, 0.32f, 0xe6b84c)
        vb.addBox(cx + 0.32f, baseY + 2.28f, cz, 0.16f, 0.28f, 0.16f, 0xfdd835)
    }

    private fun buildHangingGardens(vb: VoxelBuilder, cx: Float, cz: Float, baseY: Float, skirtBottom: Float) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 1.24f, fH, 1.24f, 0xd4c2a2)
        vb.addBox(cx, baseY + 0.28f, cz, 1.16f, 0.56f, 1.16f, 0xe6d5b8)
        vb.addBox(cx, baseY + 0.60f, cz, 1.08f, 0.12f, 1.08f, 0x43a047)
        vb.addBox(cx, baseY + 0.88f, cz, 0.80f, 0.46f, 0.80f, 0xd8c39e)
        vb.addBox(cx, baseY + 1.16f, cz, 0.74f, 0.14f, 0.74f, 0x66bb6a)
        vb.addBox(cx, baseY + 1.34f, cz, 0.34f, 0.26f, 0.34f, 0x2e7d32)
    }

    private fun buildMonumentOrHall(
        vb: VoxelBuilder,
        cx: Float,
        cz: Float,
        baseY: Float,
        skirtBottom: Float,
        name: String,
        bannerRgb: Int
    ) {
        val fH = baseY - skirtBottom
        vb.addBox(cx, skirtBottom + fH * 0.5f, cz, 0.90f, fH, 0.90f, 0x90a4ae)
        vb.addBox(cx, baseY + 0.20f, cz, 0.76f, 0.40f, 0.76f, 0xebe3d5)
        vb.addBox(cx, baseY + 0.95f, cz, 0.34f, 1.18f, 0.34f, 0xfbc02d)
        val topCol = if ("apollo" in name || "internet" in name || "cure" in name) 0x00acc1 else bannerRgb
        vb.addBox(cx, baseY + 1.66f, cz, 0.24f, 0.26f, 0.24f, topCol)
    }

    private val IGNORED_INFRA_KEYS = setOf("coinage")
}
