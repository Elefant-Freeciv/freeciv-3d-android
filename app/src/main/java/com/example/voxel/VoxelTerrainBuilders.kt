package com.example.voxel

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

object VoxelTerrainBuilders {

    private val defaultHeightCache = ConcurrentHashMap<VoxelTileId, FloatArray>()

    fun defaultGroundHeights(tileId: VoxelTileId): FloatArray =
        defaultHeightCache.getOrPut(tileId) {
            val vb = VoxelBuilder(trackGround = true)
            buildTileInto(vb, tileId, null, MatchStyle.NONE, 1, includePlinth = false)
            vb.groundHeights ?: FloatArray(400) { 0.27f }
        }

    fun surfaceHeightRange(
        groundHeights: FloatArray?,
        cx: Float,
        cz: Float,
        sx: Float,
        sz: Float,
        fallbackY: Float = 0.27f
    ): Pair<Float, Float> {
        if (groundHeights == null || groundHeights.size < 400) {
            return (fallbackY - 0.13f) to fallbackY
        }
        val gx0 = max(0, min(19, floor((cx - sx * 0.5f + 5f) * 2f + 0.001f).toInt()))
        val gx1 = max(0, min(19, floor((cx + sx * 0.5f + 5f) * 2f - 0.001f).toInt()))
        val gz0 = max(0, min(19, floor((cz - sz * 0.5f + 5f) * 2f + 0.001f).toInt()))
        val gz1 = max(0, min(19, floor((cz + sz * 0.5f + 5f) * 2f - 0.001f).toInt()))
        var minH = Float.POSITIVE_INFINITY
        var maxH = Float.NEGATIVE_INFINITY
        for (gz in gz0..gz1) {
            val row = gz * 20
            for (gx in gx0..gx1) {
                val h = groundHeights[row + gx]
                if (h > Float.NEGATIVE_INFINITY) {
                    if (h < minH) minH = h
                    if (h > maxH) maxH = h
                }
            }
        }
        if (maxH == Float.NEGATIVE_INFINITY) {
            return (fallbackY - 0.13f) to fallbackY
        }
        return minH to maxH
    }

    private data class BlendResult(val h: Float, val col: Int)

    private fun blendCellWithNeighbors(
        gx: Int,
        gz: Int,
        baseH: Float,
        baseCol: Int,
        neighbors: NeighborSet?,
        rng: DeterministicRng,
        matchStyle: MatchStyle,
        blendRadius: Int,
        selfId: VoxelTileId? = null
    ): BlendResult {
        if (neighbors == null || matchStyle == MatchStyle.NONE) {
            return BlendResult(baseH, baseCol)
        }
        var h = baseH
        var col = baseCol
        val radius = max(1, blendRadius)
        val checks = arrayOf(
            gz to neighbors.n,
            (19 - gz) to neighbors.s,
            gx to neighbors.w,
            (19 - gx) to neighbors.e
        )
        for ((dist, nb) in checks) {
            if (nb == null || dist >= radius) continue
            val prof = VoxelProfiles.EDGE_PROFILES[nb] ?: continue
            if (matchStyle == MatchStyle.BOOL) {
                val selfLand = selfId?.isLand ?: true
                if (selfLand == nb.isLand) continue
                val w = (radius - dist).toFloat() / (radius * 2.0f)
                h = h * (1f - w) + prof.h * w
                if (dist == 0 && rng.nextFloat() < 0.6f) {
                    col = prof.colors[0]
                }
            } else {
                val w = ((radius - dist).toFloat() / radius.toFloat()) * 0.55f
                h = h * (1f - w) + prof.h * w
                if (rng.nextFloat() < w * 1.15f) {
                    col = prof.colors[rng.nextInt(prof.colors.size)]
                }
            }
        }
        return BlendResult(max(0.14f, h), col)
    }

    fun addStandardPlinth(vb: VoxelBuilder, style: String = "soil") {
        when (style) {
            "soil" -> {
                vb.addBox(0f, -1.05f, 0f, 10f, 0.40f, 10f, 0x462c1c)
                vb.addBox(0f, -0.65f, 0f, 10f, 0.40f, 10f, 0x6a442a)
                vb.addBox(0f, -0.225f, 0f, 10f, 0.45f, 10f, 0x8a5d3b)
            }
            "sand" -> {
                vb.addBox(0f, -1.05f, 0f, 10f, 0.40f, 10f, 0x8b6843)
                vb.addBox(0f, -0.65f, 0f, 10f, 0.40f, 10f, 0xb58d58)
                vb.addBox(0f, -0.225f, 0f, 10f, 0.45f, 10f, 0xd8b77e)
            }
            "ocean" -> {
                vb.addBox(0f, -1.05f, 0f, 10f, 0.40f, 10f, 0x0d2235)
                vb.addBox(0f, -0.65f, 0f, 10f, 0.40f, 10f, 0x13314c)
                vb.addBox(0f, -0.225f, 0f, 10f, 0.45f, 10f, 0x1a4263)
            }
            "ice" -> {
                vb.addBox(0f, -1.05f, 0f, 10f, 0.40f, 10f, 0x15324d)
                vb.addBox(0f, -0.65f, 0f, 10f, 0.40f, 10f, 0x23537a)
                vb.addBox(0f, -0.225f, 0f, 10f, 0.45f, 10f, 0x3a7ca5)
            }
            "swamp" -> {
                vb.addBox(0f, -1.05f, 0f, 10f, 0.40f, 10f, 0x2a241b)
                vb.addBox(0f, -0.65f, 0f, 10f, 0.40f, 10f, 0x3d3626)
                vb.addBox(0f, -0.225f, 0f, 10f, 0.45f, 10f, 0x4f4a32)
            }
        }
    }

    fun addVoxelTree(
        vb: VoxelBuilder,
        cx: Float, yBase: Float, cz: Float,
        scale: Float, canopyColor: Int, shadeColor: Int, trunkColor: Int = 0x543828
    ) {
        val th = 1.15f * scale
        val tw = 0.34f * scale
        vb.addBox(cx, yBase + th * 0.5f, cz, tw, th, tw, trunkColor)
        vb.addBox(cx, yBase + 0.08f * scale, cz, tw * 1.45f, 0.16f * scale, tw * 1.45f, trunkColor)
        val cy = yBase + th
        vb.addBox(cx, cy + 0.30f * scale, cz, 1.35f * scale, 0.60f * scale, 1.35f * scale, shadeColor)
        vb.addBox(cx, cy + 0.65f * scale, cz, 1.50f * scale, 0.55f * scale, 1.15f * scale, canopyColor)
        vb.addBox(cx, cy + 0.65f * scale, cz, 1.15f * scale, 0.55f * scale, 1.50f * scale, canopyColor)
        vb.addBox(cx, cy + 1.05f * scale, cz, 1.10f * scale, 0.45f * scale, 1.10f * scale, canopyColor)
        vb.addBox(cx, cy + 1.32f * scale, cz, 0.65f * scale, 0.25f * scale, 0.65f * scale, canopyColor)
    }

    private fun addPineTree(vb: VoxelBuilder, cx: Float, yBase: Float, cz: Float, scale: Float, c1: Int, c2: Int) {
        vb.addBox(cx, yBase + 0.25f * scale, cz, 0.22f * scale, 0.5f * scale, 0.22f * scale, 0x4e342e)
        vb.addBox(cx, yBase + 0.55f * scale, cz, 0.9f * scale, 0.35f * scale, 0.9f * scale, c1)
        vb.addBox(cx, yBase + 0.85f * scale, cz, 0.7f * scale, 0.35f * scale, 0.7f * scale, c2)
        vb.addBox(cx, yBase + 1.15f * scale, cz, 0.45f * scale, 0.32f * scale, 0.45f * scale, c2)
        vb.addBox(cx, yBase + 1.4f * scale, cz, 0.22f * scale, 0.22f * scale, 0.22f * scale, c2)
    }

    private fun addSheep(vb: VoxelBuilder, cx: Float, yBase: Float, cz: Float, rot90: Boolean = false) {
        val w = if (rot90) 0.30f else 0.42f
        val d = if (rot90) 0.42f else 0.30f
        vb.addBox(cx, yBase + 0.22f, cz, w, 0.24f, d, 0xf4f1ea)
        vb.addBox(cx + (if (rot90) 0f else 0.22f), yBase + 0.26f, cz + (if (rot90) 0.22f else 0f), 0.16f, 0.16f, 0.16f, 0x3a3532)
        vb.addBox(cx - w * 0.3f, yBase + 0.06f, cz - d * 0.3f, 0.07f, 0.12f, 0.07f, 0x3a3532)
        vb.addBox(cx + w * 0.3f, yBase + 0.06f, cz - d * 0.3f, 0.07f, 0.12f, 0.07f, 0x3a3532)
        vb.addBox(cx - w * 0.3f, yBase + 0.06f, cz + d * 0.3f, 0.07f, 0.12f, 0.07f, 0x3a3532)
        vb.addBox(cx + w * 0.3f, yBase + 0.06f, cz + d * 0.3f, 0.07f, 0.12f, 0.07f, 0x3a3532)
    }

    private fun addCow(vb: VoxelBuilder, cx: Float, yBase: Float, cz: Float, rot90: Boolean = false) {
        val w = if (rot90) 0.32f else 0.52f
        val d = if (rot90) 0.52f else 0.32f
        vb.addBox(cx, yBase + 0.26f, cz, w, 0.28f, d, 0xf5f5f5)
        vb.addBox(cx, yBase + 0.31f, cz + (if (rot90) 0.04f else 0f), w * 0.45f, 0.20f, d * 0.85f, 0x2b2b2b)
        vb.addBox(cx + (if (rot90) 0f else 0.28f), yBase + 0.30f, cz + (if (rot90) 0.28f else 0f), 0.18f, 0.18f, 0.18f, 0x2b2b2b)
        vb.addBox(cx - w * 0.32f, yBase + 0.07f, cz - d * 0.32f, 0.08f, 0.14f, 0.08f, 0x2b2b2b)
        vb.addBox(cx + w * 0.32f, yBase + 0.07f, cz - d * 0.32f, 0.08f, 0.14f, 0.08f, 0x2b2b2b)
        vb.addBox(cx - w * 0.32f, yBase + 0.07f, cz + d * 0.32f, 0.08f, 0.14f, 0.08f, 0x2b2b2b)
        vb.addBox(cx + w * 0.32f, yBase + 0.07f, cz + d * 0.32f, 0.08f, 0.14f, 0.08f, 0x2b2b2b)
    }

    fun addPitchedBuilding(
        vb: VoxelBuilder,
        cx: Float, yBase: Float, cz: Float,
        w: Float, h: Float, d: Float,
        wallColor: Int, roofColor: Int, trimColor: Int,
        rotY90: Boolean = false
    ) {
        val bw = if (rotY90) d else w
        val bd = if (rotY90) w else d
        vb.addBox(cx, yBase + h * 0.5f, cz, bw, h, bd, wallColor)
        vb.addBox(cx - bw * 0.48f, yBase + h * 0.5f, cz - bd * 0.48f, 0.12f, h, 0.12f, trimColor)
        vb.addBox(cx + bw * 0.48f, yBase + h * 0.5f, cz - bd * 0.48f, 0.12f, h, 0.12f, trimColor)
        vb.addBox(cx - bw * 0.48f, yBase + h * 0.5f, cz + bd * 0.48f, 0.12f, h, 0.12f, trimColor)
        vb.addBox(cx + bw * 0.48f, yBase + h * 0.5f, cz + bd * 0.48f, 0.12f, h, 0.12f, trimColor)
        vb.addBox(cx, yBase + 0.30f, cz + bd * 0.51f, 0.32f, 0.55f, 0.06f, 0x4e342e)
        vb.addBox(cx - bw * 0.25f, yBase + h * 0.55f, cz + bd * 0.51f, 0.22f, 0.22f, 0.06f, 0xe3f2fd)
        vb.addBox(cx + bw * 0.25f, yBase + h * 0.55f, cz + bd * 0.51f, 0.22f, 0.22f, 0.06f, 0xe3f2fd)
        val steps = 4
        for (s in 0 until steps) {
            val frac = s.toFloat() / steps
            val ry = yBase + h + s * 0.22f + 0.11f
            if (!rotY90) {
                vb.addBox(cx, ry, cz, bw + 0.26f, 0.22f, bd * (1.12f - frac * 0.78f), roofColor)
            } else {
                vb.addBox(cx, ry, cz, bw * (1.12f - frac * 0.78f), 0.22f, bd + 0.26f, roofColor)
            }
        }
    }

    fun buildTileInto(
        vb: VoxelBuilder,
        tileId: VoxelTileId,
        neighbors: NeighborSet? = null,
        matchStyle: MatchStyle = MatchStyle.FULL,
        blendRadius: Int = 3,
        includePlinth: Boolean = true
    ) {
        when (tileId) {
            VoxelTileId.FOREST -> buildForest(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.MEADOW -> buildMeadow(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.PLAINS -> buildPlains(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.JUNGLE -> buildJungle(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.HILLS -> buildHills(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.MOUNTAINS -> buildMountains(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.DESERT -> buildDesert(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.SWAMP -> buildSwamp(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.TUNDRA -> buildTundra(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.ICE -> buildIce(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.COAST -> buildCoast(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.LAKE -> buildLake(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.OCEAN -> buildOcean(vb, includePlinth)
            VoxelTileId.CITY -> buildCity(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.ANCIENT -> buildAncient(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.MEDIEVAL -> buildMedieval(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.HOMESTEAD -> buildHomestead(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.WATERMILL -> buildWatermill(vb, neighbors, matchStyle, blendRadius, includePlinth)
            VoxelTileId.REDBARN -> buildRedBarn(vb, neighbors, matchStyle, blendRadius, includePlinth)
        }
    }

    private fun buildForest(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(101)
        if (plinth) addStandardPlinth(vb, "soil")
        val grassPalette = intArrayOf(0x558b2f, 0x689f38, 0x4d7c2b, 0x7cb342)
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val r = rng.nextFloat()
                val isDirt = (gx + gz in 15..20 && r > 0.72f)
                val rawH = if (r > 0.8f) 0.32f else 0.22f
                val rawCol = if (isDirt) 0x6f5236 else grassPalette[min(3, (r * 4f).toInt())]
                val res = blendCellWithNeighbors(gx, gz, rawH, rawCol, nb, rng, ms, br, VoxelTileId.FOREST)
                vb.addCell(gx, gz, 0f, res.h, res.col)
            }
        }
        val trees = arrayOf(
            floatArrayOf(-3.4f, -3.4f, 1.25f),
            floatArrayOf(-1.2f, -3.5f, 1.35f),
            floatArrayOf(1.3f, -3.4f, 1.20f),
            floatArrayOf(3.4f, -3.1f, 1.15f),
            floatArrayOf(-3.5f, -1.0f, 1.30f),
            floatArrayOf(-1.3f, -1.2f, 1.15f),
            floatArrayOf(1.1f, -1.1f, 1.25f),
            floatArrayOf(3.5f, -0.8f, 1.30f),
            floatArrayOf(-3.2f, 1.4f, 1.15f),
            floatArrayOf(-0.9f, 1.2f, 1.22f),
            floatArrayOf(1.4f, 1.3f, 1.18f),
            floatArrayOf(3.3f, 1.6f, 1.10f),
            floatArrayOf(-1.8f, 3.3f, 1.05f),
            floatArrayOf(0.8f, 3.4f, 1.12f),
            floatArrayOf(3.2f, 3.5f, 0.95f)
        )
        val treeCols = arrayOf(
            0x689f38 to 0x4e7c29, 0x8bc34a to 0x558b2f, 0x388e3c to 0x256029, 0x689f38 to 0x4d7c2b,
            0x7cb342 to 0x558b2f, 0xe67e22 to 0xb95812, 0x2e7d32 to 0x1b5e20, 0xe67e22 to 0xc05a11,
            0x2e7d32 to 0x1b5e20, 0xf39c12 to 0xc8770a, 0x8bc34a to 0x689f38, 0xd35400 to 0x9e3e00,
            0x7cb342 to 0x558b2f, 0xe67e22 to 0xb95812, 0x388e3c to 0x256029
        )
        trees.forEachIndexed { idx, t ->
            addVoxelTree(vb, t[0], 0.22f, t[1], t[2], treeCols[idx].first, treeCols[idx].second)
        }
        vb.addBox(-0.1f, 0.34f, 2.5f, 1.4f, 0.24f, 0.26f, 0x5d4037)
        vb.addBox(-2.4f, 0.32f, 0.2f, 0.26f, 0.22f, 1.1f, 0x4e342e)
        for (i in 0 until 20) {
            val bx = -4.0f + rng.nextFloat() * 8.0f
            val bz = -4.0f + rng.nextFloat() * 8.0f
            if (rng.nextFloat() > 0.35f) {
                vb.addBox(bx, 0.38f, bz, 0.38f, 0.28f, 0.38f, if (rng.nextFloat() > 0.5f) 0x558b2f else 0x33691e)
            } else {
                vb.addBox(bx, 0.30f, bz, 0.08f, 0.12f, 0.08f, 0xf5f5f5)
                vb.addBox(bx, 0.38f, bz, 0.16f, 0.09f, 0.16f, 0xd32f2f)
            }
        }
    }

    private fun buildMeadow(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(202)
        if (plinth) addStandardPlinth(vb, "soil")
        val flowerColors = intArrayOf(0xfdd835, 0xf48fb1, 0xffffff, 0x64b5f6)
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val dx = (gx - 9.5f) / 9.5f
                val dz = (gz - 9.5f) / 9.5f
                val dist = sqrt(dx * dx + dz * dz)
                var rawH = 0.25f
                var rawCol = 0x8bc34a
                if (dist > 0.58f) { rawH = 0.50f; rawCol = 0x7cb342 }
                if (dist > 0.82f && (gx < 12 || gz < 12)) { rawH = 0.75f; rawCol = 0x689f38 }
                if (rng.nextFloat() > 0.82f) rawCol = 0x9ccc65
                val res = blendCellWithNeighbors(gx, gz, rawH, rawCol, nb, rng, ms, br)
                vb.addCell(gx, gz, 0f, res.h, res.col)

                val r = rng.nextFloat()
                if (r > 0.86f) {
                    val fx = -4.75f + gx * 0.5f + (rng.nextFloat() - 0.5f) * 0.2f
                    val fz = -4.75f + gz * 0.5f + (rng.nextFloat() - 0.5f) * 0.2f
                    vb.addBox(fx, res.h + 0.07f, fz, 0.08f, 0.14f, 0.08f, 0x43a047)
                    vb.addBox(fx, res.h + 0.16f, fz, 0.16f, 0.08f, 0.16f, flowerColors[rng.nextInt(4)])
                } else if (r < 0.05f) {
                    vb.addBox(-4.75f + gx * 0.5f, res.h + 0.18f, -4.75f + gz * 0.5f, 0.42f, 0.36f, 0.42f, 0x4e7c29)
                }
            }
        }
        vb.addBox(-2.8f, 0.5f + 0.7f * 0.4f, -2.5f, 0.8f, 0.7f * 0.8f, 0.8f * 0.9f, 0x8c8f94)
        vb.recordGroundSurface(-2.8f, -2.5f, 0.8f, 0.72f, 0.5f + 0.7f * 0.8f)
        vb.addBox(2.9f, 0.5f + 0.8f * 0.4f, -1.6f, 0.7f, 0.8f * 0.8f, 0.7f * 0.9f, 0x8c8f94)
        vb.recordGroundSurface(2.9f, -1.6f, 0.7f, 0.63f, 0.5f + 0.8f * 0.8f)
        vb.addBox(-1.9f, 0.5f + 0.6f * 0.4f, 2.7f, 0.55f, 0.6f * 0.8f, 0.55f * 0.9f, 0x8c8f94)
        vb.recordGroundSurface(-1.9f, 2.7f, 0.55f, 0.495f, 0.5f + 0.6f * 0.8f)
    }

    private fun buildPlains(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(3030)
        if (plinth) addStandardPlinth(vb, "soil")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val swell = sin(gx * 0.3f) * cos(gz * 0.25f) * 0.12f
                val rawH = max(0.24f, round((0.30f + swell) / 0.12f) * 0.12f)
                val r = rng.nextFloat()
                val rawCol = when {
                    r > 0.6f -> 0xc4aa48
                    r > 0.28f -> 0xa89a3e
                    else -> 0x8e8c3a
                }
                val res = blendCellWithNeighbors(gx, gz, rawH, rawCol, nb, rng, ms, br)
                vb.addCell(gx, gz, 0f, res.h, res.col)
                if (r > 0.88f) {
                    vb.addBox(-4.75f + gx * 0.5f, res.h + 0.10f, -4.75f + gz * 0.5f, 0.16f, 0.20f, 0.16f, 0xd9bf5b)
                }
            }
        }
        fun addAcacia(ax: Float, az: Float, sc: Float) {
            vb.addBox(ax, 0.30f + 0.55f * sc, az, 0.22f * sc, 1.10f * sc, 0.22f * sc, 0x6d4c41)
            vb.addBox(ax, 0.30f + 1.15f * sc, az, 1.85f * sc, 0.26f * sc, 1.55f * sc, 0x688f32)
            vb.addBox(ax + 0.25f * sc, 0.30f + 1.32f * sc, az - 0.15f * sc, 1.25f * sc, 0.18f * sc, 1.10f * sc, 0x7ca33c)
        }
        addAcacia(-2.5f, -2.2f, 1.05f)
        addAcacia(2.6f, 1.8f, 0.90f)
        vb.addBox(2.4f, 0.52f, -2.5f, 1.1f, 0.45f, 0.8f, 0xb58d58)
        vb.recordGroundSurface(2.4f, -2.5f, 1.1f, 0.8f, 0.745f)
        vb.addBox(2.6f, 0.82f, -2.4f, 0.65f, 0.25f, 0.5f, 0xc99f68)
        vb.recordGroundSurface(2.6f, -2.4f, 0.65f, 0.5f, 0.945f)
        vb.addBox(-1.2f, 0.50f, 2.2f, 0.54f, 0.30f, 0.34f, 0x4e342e)
        vb.addBox(-0.9f, 0.56f, 2.2f, 0.24f, 0.26f, 0.36f, 0x3e2723)
    }

    private fun buildJungle(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(4040)
        if (plinth) addStandardPlinth(vb, "swamp")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val rawH = if (rng.nextFloat() > 0.7f) 0.34f else 0.24f
                val rawCol = if (rng.nextFloat() > 0.5f) 0x265c2b else 0x326e34
                val res = blendCellWithNeighbors(gx, gz, rawH, rawCol, nb, rng, ms, br)
                vb.addCell(gx, gz, 0f, res.h, res.col)
                if (rng.nextFloat() > 0.86f) {
                    val fx = -4.75f + gx * 0.5f
                    val fz = -4.75f + gz * 0.5f
                    vb.addBox(fx, res.h + 0.14f, fz, 0.32f, 0.24f, 0.32f, 0x43a047)
                    if (rng.nextFloat() > 0.6f) {
                        vb.addBox(fx, res.h + 0.28f, fz, 0.14f, 0.10f, 0.14f, if (rng.nextFloat() > 0.5f) 0xff4081 else 0xffeb3b)
                    }
                }
            }
        }
        val jTrees = arrayOf(
            Triple(-3.0f, -2.8f, 1.45f) to (0x1b5e20 to 0x2e7d32),
            Triple(0.2f, -3.0f, 1.55f) to (0x2e7d32 to 0x388e3c),
            Triple(3.1f, -2.5f, 1.35f) to (0x1b5e20 to 0x43a047),
            Triple(-2.8f, 0.6f, 1.40f) to (0x2e7d32 to 0x1b5e20),
            Triple(1.2f, 0.4f, 1.50f) to (0x388e3c to 0x2e7d32),
            Triple(-1.5f, 3.1f, 1.30f) to (0x1b5e20 to 0x388e3c),
            Triple(2.9f, 2.8f, 1.38f) to (0x2e7d32 to 0x43a047)
        )
        jTrees.forEach { (pos, cols) ->
            addVoxelTree(vb, pos.first, 0.24f, pos.second, pos.third, cols.first, cols.second, 0x4e342e)
            vb.addBox(pos.first + 0.55f, 1.45f, pos.second + 0.45f, 0.12f, 0.75f, 0.12f, 0x66bb6a)
        }
    }

    private fun buildHills(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(707)
        if (plinth) addStandardPlinth(vb, "soil")
        val mounds = arrayOf(
            floatArrayOf(7.5f, 5.5f, 7.2f, 3.4f),
            floatArrayOf(14.5f, 11.5f, 6.4f, 2.5f),
            floatArrayOf(5.5f, 13.5f, 5.5f, 2.1f)
        )
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                var h0 = 0.25f
                for (m in mounds) {
                    val d = sqrt((gx - m[0]) * (gx - m[0]) + (gz - m[1]) * (gz - m[1]))
                    val v = max(0f, 1f - d / m[2])
                    val mh = sin(v * PI.toFloat() * 0.5f) * m[3]
                    if (mh > h0) h0 = mh
                }
                val qh = max(0.28f, round(h0 / 0.28f) * 0.28f)
                val pathCenter = 11.5f + sin(gx * 0.35f) * 1.8f
                val isPath = kotlin.math.abs(gz - pathCenter) < 0.85f && qh < 1.1f
                val rawCol = when {
                    isPath -> 0xd5bc8f
                    qh > 2.2f -> 0x9ccc65
                    qh > 1.2f -> 0x8bc34a
                    rng.nextFloat() > 0.7f -> 0x689f38
                    else -> 0x7cb342
                }
                val res = blendCellWithNeighbors(gx, gz, qh, rawCol, nb, rng, ms, br)
                vb.addCell(gx, gz, 0f, res.h, res.col)
                if (!isPath && rng.nextFloat() > 0.90f) {
                    vb.addBox(-4.75f + gx * 0.5f, res.h + 0.16f, -4.75f + gz * 0.5f, 0.38f, 0.32f, 0.38f, 0x4e7c29)
                }
            }
        }
    }

    private fun buildMountains(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(606)
        if (plinth) addStandardPlinth(vb, "soil")
        val peaks = arrayOf(
            floatArrayOf(9.5f, 5.5f, 9.2f, 5.6f),
            floatArrayOf(4.5f, 12.2f, 6.0f, 3.4f),
            floatArrayOf(14.8f, 11.8f, 6.2f, 3.6f)
        )
        val rockPalette = intArrayOf(0x545b63, 0x666e78, 0x464c54, 0x727a84)
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                var h0 = 0.25f
                for (p in peaks) {
                    val d = sqrt((gx - p[0]) * (gx - p[0]) + (gz - p[1]) * (gz - p[1]))
                    val v = max(0f, 1f - d / p[2])
                    val crag = (sin(gx * 1.1f) * cos(gz * 1.1f)) * 0.18f
                    val ph = v.pow(1.22f) * p[3] + (if (v > 0.2f) crag else 0f)
                    if (ph > h0) h0 = ph
                }
                val qh = max(0.28f, round(h0 / 0.30f) * 0.30f)
                val tarnDist = sqrt((gx - 9.5f) * (gx - 9.5f) + (gz - 14.2f) * (gz - 14.2f))
                val isStream = (gx in 9..10 && gz >= 15)

                if (tarnDist < 2.2f || isStream) {
                    vb.addCell(gx, gz, 0f, 0.14f, 0x3a4b5c)
                    vb.addCell(gx, gz, 0.14f, 0.28f, 0x1ca3ec, transparent = true, opacity = 0.80f)
                } else if (qh <= 0.62f) {
                    val gCol = if (rng.nextFloat() > 0.5f) 0x4c8c2b else if (rng.nextFloat() > 0.5f) 0x5ea336 else 0x3d7522
                    val res = blendCellWithNeighbors(gx, gz, qh, gCol, nb, rng, ms, br)
                    vb.addCell(gx, gz, 0f, res.h, res.col)
                    if (rng.nextFloat() > 0.72f && !(gx in 7..12 && gz >= 13)) {
                        addPineTree(vb, -4.75f + gx * 0.5f, res.h, -4.75f + gz * 0.5f, 0.65f + rng.nextFloat() * 0.35f, 0x1b4d2b, 0x276b3b)
                    }
                } else {
                    val rockCol = rockPalette[(gx + gz * 3) % rockPalette.size]
                    val snowThreshold = 2.35f + sin(gx * 0.8f) * 0.25f
                    if (qh >= snowThreshold) {
                        vb.addCell(gx, gz, 0f, qh - 0.30f, rockCol)
                        vb.addCell(gx, gz, qh - 0.30f, qh, 0xf7fbff)
                    } else {
                        val res = blendCellWithNeighbors(gx, gz, qh, rockCol, nb, rng, ms, br)
                        vb.addCell(gx, gz, 0f, res.h, res.col)
                        if (res.h < 1.35f && rng.nextFloat() > 0.86f) {
                            addPineTree(vb, -4.75f + gx * 0.5f, res.h, -4.75f + gz * 0.5f, 0.55f, 0x1f5430, 0xdbeaf5)
                        }
                    }
                }
            }
        }
        addPitchedBuilding(vb, -2.1f, 0.30f, 3.3f, 1.1f, 0.65f, 0.9f, 0x795548, 0xb0bec5, 0x4e342e, false)
        vb.addBox(-1.1f, 0.34f, 3.6f, 0.24f, 0.10f, 0.24f, 0x546e7a)
        vb.addBox(-1.1f, 0.42f, 3.6f, 0.14f, 0.14f, 0.14f, 0xff6d00)
    }

    private fun buildDesert(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(1111)
        if (plinth) addStandardPlinth(vb, "sand")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val dox = gx - 11.5f; val doz = gz - 14.5f
                val oasisDist = sqrt(dox * dox + doz * doz)
                val dMesa1 = sqrt((gx - 5.5f) * (gx - 5.5f) + (gz - 4.5f) * (gz - 4.5f))
                val dMesa2 = sqrt((gx - 15.5f) * (gx - 15.5f) + (gz - 7.5f) * (gz - 7.5f))
                when {
                    oasisDist < 2.6f -> {
                        vb.addCell(gx, gz, 0f, 0.08f, 0x9ccc65)
                        vb.addCell(gx, gz, 0.08f, 0.22f, 0x26c6da, transparent = true, opacity = 0.78f)
                    }
                    oasisDist < 3.6f -> vb.addCell(gx, gz, 0f, 0.26f, if (rng.nextFloat() > 0.35f) 0x66bb6a else 0xedd5a7)
                    dMesa1 < 3.4f -> {
                        val mh = if (dMesa1 < 1.8f) 2.45f else if (dMesa1 < 2.6f) 1.55f else 0.85f
                        vb.addCell(gx, gz, 0f, mh, if (dMesa1 < 2.2f) 0xc87d4b else 0xb86c3d)
                    }
                    dMesa2 < 2.8f -> {
                        val mh = if (dMesa2 < 1.4f) 1.85f else 0.95f
                        vb.addCell(gx, gz, 0f, mh, 0xc47442)
                    }
                    else -> {
                        val dune = sin(gx * 0.35f + gz * 0.2f) * 0.28f + 0.42f
                        val qh = max(0.24f, round(dune / 0.18f) * 0.18f)
                        val res = blendCellWithNeighbors(gx, gz, qh, if (rng.nextFloat() > 0.5f) 0xedd5a7 else 0xe2c38d, nb, rng, ms, br)
                        vb.addCell(gx, gz, 0f, res.h, res.col)
                    }
                }
            }
        }
        fun addPalm(px: Float, pz: Float, h: Float) {
            vb.addBox(px, 0.26f + h * 0.5f, pz, 0.20f, h, 0.20f, 0x8d6e63)
            val topY = 0.26f + h
            vb.addBox(px + 0.4f, topY, pz, 0.75f, 0.14f, 0.26f, 0x43a047)
            vb.addBox(px - 0.4f, topY, pz, 0.75f, 0.14f, 0.26f, 0x43a047)
            vb.addBox(px, topY, pz + 0.4f, 0.26f, 0.14f, 0.75f, 0x66bb6a)
            vb.addBox(px, topY, pz - 0.4f, 0.26f, 0.14f, 0.75f, 0x66bb6a)
        }
        addPalm(2.3f, 2.2f, 1.35f)
        addPalm(-0.3f, 3.0f, 1.10f)
        vb.addBox(-3.2f, 0.65f, 2.1f, 0.18f, 0.55f, 0.18f, 0x558b2f)
        vb.addBox(-3.4f, 0.72f, 2.1f, 0.22f, 0.14f, 0.14f, 0x558b2f)
    }

    private fun buildSwamp(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(1414)
        if (plinth) addStandardPlinth(vb, "swamp")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val n = sin(gx * 0.42f) * cos(gz * 0.38f) + sin((gx + gz) * 0.25f) * 0.45f
                val isIsland = n > 0.15f || (gx < 4 && gz < 5)
                if (isIsland) {
                    val rawH = if (n > 0.65f) 0.44f else 0.30f
                    val rawCol = if (rng.nextFloat() > 0.4f) 0x4a5d2e else if (rng.nextFloat() > 0.5f) 0x5c6b32 else 0x4e4431
                    val res = blendCellWithNeighbors(gx, gz, rawH, rawCol, nb, rng, ms, br)
                    vb.addCell(gx, gz, 0f, res.h, res.col)
                    if (rng.nextFloat() > 0.84f) {
                        val fx = -4.75f + gx * 0.5f; val fz = -4.75f + gz * 0.5f
                        vb.addBox(fx, res.h + 0.16f, fz, 0.14f, 0.32f, 0.14f, 0x689f38)
                        vb.addBox(fx, res.h + 0.32f, fz, 0.12f, 0.14f, 0.12f, 0x4e342e)
                    }
                } else {
                    vb.addCell(gx, gz, -0.2f, 0.04f, 0x2a3324)
                    vb.addCell(gx, gz, 0.04f, 0.22f, if (rng.nextFloat() > 0.5f) 0x3e6347 else 0x355740, transparent = true, opacity = 0.80f)
                    if (rng.nextFloat() > 0.86f) {
                        val lx = -4.75f + gx * 0.5f; val lz = -4.75f + gz * 0.5f
                        vb.addBox(lx, 0.23f, lz, 0.34f, 0.04f, 0.34f, 0x43a047)
                        if (rng.nextFloat() > 0.55f) vb.addBox(lx, 0.28f, lz, 0.14f, 0.10f, 0.14f, 0xf48fb1)
                    }
                }
            }
        }
        fun addCypress(cx: Float, cz: Float, sc: Float) {
            vb.addBox(cx, 0.55f * sc, cz, 0.55f * sc, 0.50f * sc, 0.55f * sc, 0x3e2723)
            vb.addBox(cx, 1.35f * sc, cz, 0.34f * sc, 1.40f * sc, 0.34f * sc, 0x4e342e)
            val cy = 2.0f * sc
            vb.addBox(cx, cy, cz, 1.8f * sc, 0.45f * sc, 1.8f * sc, 0x33691e)
            vb.addBox(cx, cy + 0.38f * sc, cz, 1.3f * sc, 0.38f * sc, 1.3f * sc, 0x558b2f)
            vb.addBox(cx - 0.72f * sc, cy - 0.38f * sc, cz + 0.45f * sc, 0.12f, 0.55f * sc, 0.12f, 0x7cb342)
            vb.addBox(cx + 0.68f * sc, cy - 0.42f * sc, cz - 0.35f * sc, 0.12f, 0.62f * sc, 0.12f, 0x689f38)
        }
        addCypress(-3.1f, -2.8f, 1.15f)
        addCypress(2.8f, -2.6f, 1.05f)
        addCypress(-2.4f, 2.7f, 0.95f)
        addCypress(3.2f, 2.5f, 1.00f)
        vb.addBox(0.7f, 0.32f, 0.4f, 1.45f, 0.24f, 0.28f, 0x4e342e)
        vb.addBox(0.8f, 0.45f, 0.4f, 0.55f, 0.08f, 0.22f, 0x689f38)
        vb.addBox(-0.6f, 0.42f, -0.5f, 0.12f, 0.36f, 0.12f, 0x689f38)
        vb.addBox(-0.6f, 0.60f, -0.5f, 0.12f, 0.14f, 0.12f, 0x4e342e)
    }

    private fun buildTundra(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(1616)
        if (plinth) addStandardPlinth(vb, "soil")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val pondDist = sqrt((gx - 13.5f) * (gx - 13.5f) + (gz - 13.0f) * (gz - 13.0f))
                val hillVal = max(0f, 1f - sqrt((gx - 5.5f) * (gx - 5.5f) + (gz - 5.5f) * (gz - 5.5f)) / 7.5f)
                val rawH = max(0.26f, round((0.30f + hillVal * 1.65f) / 0.26f) * 0.26f)
                if (pondDist < 2.6f) {
                    vb.addCell(gx, gz, 0f, 0.10f, 0x37474f)
                    vb.addCell(gx, gz, 0.10f, 0.24f, 0x4fc3f7, transparent = true, opacity = 0.78f)
                } else {
                    val r = rng.nextFloat()
                    val rawCol = when {
                        rawH > 1.25f || r > 0.72f -> 0xeef4f8
                        r > 0.45f -> 0xa64d32
                        r > 0.30f -> 0x8c7a53
                        else -> 0x7a8a4b
                    }
                    val res = blendCellWithNeighbors(gx, gz, rawH, rawCol, nb, rng, ms, br)
                    vb.addCell(gx, gz, 0f, res.h, res.col)
                    if (r < 0.08f && res.h < 1.2f) {
                        vb.addBox(-4.75f + gx * 0.5f, res.h + 0.14f, -4.75f + gz * 0.5f, 0.32f, 0.24f, 0.32f, if (rng.nextFloat() > 0.5f) 0xb74128 else 0x5f6f36)
                    }
                }
            }
        }
        vb.addBox(-2.2f, 1.65f, -2.2f, 0.52f, 0.24f, 0.42f, 0x5c646d)
        vb.addBox(-2.2f, 1.92f, -2.2f, 0.34f, 0.30f, 0.30f, 0x6e7680)
        vb.addBox(-2.2f, 2.15f, -2.2f, 0.56f, 0.16f, 0.22f, 0x7a828c)
        vb.addBox(-2.2f, 2.34f, -2.2f, 0.24f, 0.22f, 0.22f, 0x606870)
        vb.addBox(-1.6f, 0.48f, 2.5f, 1.2f, 0.45f, 1.1f, 0xd97706)
        vb.addBox(-1.6f, 0.80f, 2.5f, 0.75f, 0.25f, 1.1f, 0xf59e0b)
    }

    private fun buildIce(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(1515)
        if (plinth) addStandardPlinth(vb, "ice")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val crevasse = kotlin.math.abs(gx - (10f + sin(gz * 0.35f) * 2.5f)) < 1.6f
                if (crevasse) {
                    vb.addCell(gx, gz, -0.2f, 0.06f, 0x154360)
                    vb.addCell(gx, gz, 0.06f, 0.24f, 0x0288d1, transparent = true, opacity = 0.78f)
                } else {
                    val d1 = sqrt((gx - 4.5f) * (gx - 4.5f) + (gz - 5.0f) * (gz - 5.0f))
                    val d2 = sqrt((gx - 15.0f) * (gx - 15.0f) + (gz - 6.5f) * (gz - 6.5f))
                    val hBase = max(0.28f, 0.42f + sin(gx * 0.4f) * cos(gz * 0.4f) * 0.14f)
                    val rawCol = if (rng.nextFloat() > 0.35f) 0xeef6fc else 0xd8ecf8
                    val res = blendCellWithNeighbors(gx, gz, hBase, rawCol, nb, rng, ms, br)
                    vb.addCell(gx, gz, 0f, res.h, res.col)
                    if (d1 < 3.4f) {
                        val ih = round((1f - d1 / 3.4f) * 5f) * 0.45f + 0.5f
                        vb.addCell(gx, gz, res.h, res.h + ih, if (d1 < 1.5f) 0x81d4fa else 0x29b6f6, transparent = true, opacity = 0.80f)
                    } else if (d2 < 2.8f) {
                        val ih = round((1f - d2 / 2.8f) * 4f) * 0.42f + 0.4f
                        vb.addCell(gx, gz, res.h, res.h + ih, if (d2 < 1.2f) 0xb3e5fc else 0x29b6f6, transparent = true, opacity = 0.80f)
                    }
                }
            }
        }
        vb.addBox(-0.8f, 0.85f, 2.2f, 0.55f, 1.15f, 0.65f, 0x4fc3f7, transparent = true, opacity = 0.82f)
        vb.addBox(1.2f, 0.85f, 2.2f, 0.55f, 1.15f, 0.65f, 0x4fc3f7, transparent = true, opacity = 0.82f)
        vb.addBox(0.2f, 1.48f, 2.2f, 2.55f, 0.42f, 0.65f, 0xb3e5fc, transparent = true, opacity = 0.84f)
        vb.recordGroundSurface(0.2f, 2.2f, 2.55f, 0.65f, 1.69f)
        fun addPenguin(px: Float, py: Float, pz: Float) {
            vb.addBox(px, py + 0.18f, pz, 0.22f, 0.32f, 0.20f, 0x1e293b)
            vb.addBox(px, py + 0.16f, pz + 0.08f, 0.14f, 0.22f, 0.08f, 0xffffff)
            vb.addBox(px, py + 0.28f, pz + 0.13f, 0.08f, 0.06f, 0.08f, 0xff9800)
        }
        addPenguin(2.6f, 0.42f, 2.5f)
        addPenguin(3.2f, 0.42f, 3.0f)
        addPenguin(-2.9f, 0.42f, 2.9f)
    }

    private fun buildCoast(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(404)
        val useMatch = ms != MatchStyle.NONE
        val landN = if (useMatch) (nb?.n?.isLand ?: true) else true
        val landS = if (useMatch) (nb?.s?.isLand ?: false) else false
        val landW = if (useMatch) (nb?.w?.isLand ?: true) else true
        val landE = if (useMatch) (nb?.e?.isLand ?: false) else false
        val hasAnyLand = landN || landS || landW || landE
        if (plinth) addStandardPlinth(vb, if (hasAnyLand) "sand" else "ocean")

        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                var landInfluence = 0f
                val wave = sin(gx * 0.35f + gz * 0.30f) * 0.035f
                if (landN) landInfluence = max(landInfluence, max(0f, 1f - gz / 9.5f))
                if (landS) landInfluence = max(landInfluence, max(0f, 1f - (19 - gz) / 9.5f))
                if (landW) landInfluence = max(landInfluence, max(0f, 1f - gx / 9.5f))
                if (landE) landInfluence = max(landInfluence, max(0f, 1f - (19 - gx) / 9.5f))
                val shoreScore = landInfluence + wave

                if (hasAnyLand && shoreScore > 0.34f) {
                    if (shoreScore > 0.52f) {
                        val rawH = if (shoreScore > 0.78f) 0.50f else 0.36f
                        val rawCol = if (rng.nextFloat() > 0.5f) 0x689f38 else if (rng.nextFloat() > 0.3f) 0x7cb342 else 0x558b2f
                        val res = blendCellWithNeighbors(gx, gz, rawH, rawCol, nb, rng, ms, br)
                        vb.addCell(gx, gz, 0f, res.h, res.col)
                        if (rng.nextFloat() > 0.87f) {
                            vb.addBox(-4.75f + gx * 0.5f, res.h + 0.13f, -4.75f + gz * 0.5f, 0.30f, 0.24f, 0.30f, 0x4e7c29)
                        }
                    } else {
                        val h = if (shoreScore > 0.43f) 0.28f else 0.20f
                        vb.addCell(gx, gz, 0f, h, if (rng.nextFloat() > 0.5f) 0xf2e0b6 else 0xe6cf9e)
                    }
                } else {
                    val depth = if (hasAnyLand) min(0.9f, max(0.12f, (0.40f - shoreScore) * 2.0f)) else 0.75f
                    val bedH = max(-0.55f, 0.12f - depth * 0.7f)
                    val bedCol = if (depth < 0.38f) 0xc2b086 else 0x6f8e82
                    vb.addCell(gx, gz, -0.5f, bedH, bedCol)
                    val wCol = if (depth < 0.32f) 0x64e5ee else if (depth < 0.58f) 0x26c6da else 0x0097a7
                    vb.addCell(gx, gz, bedH, 0.16f, wCol, transparent = true, opacity = 0.74f)
                    if (hasAnyLand && shoreScore > 0.26f && rng.nextFloat() > 0.45f) {
                        vb.addCell(gx, gz, 0.15f, 0.19f, 0xe0f7fa)
                    }
                }
            }
        }
        val coralColors = intArrayOf(0xff6b6b, 0xff9f43, 0xf368e0, 0xfeca57, 0x48dbfb, 0xa29bfe)
        for (i in 0 until 16) {
            val cx = -4.0f + rng.nextFloat() * 8.0f
            val cz = -4.0f + rng.nextFloat() * 8.0f
            val gx = min(19, max(0, ((cx + 5f) * 2f).toInt()))
            val gz = min(19, max(0, ((cz + 5f) * 2f).toInt()))
            var li = 0f
            if (landN) li = max(li, max(0f, 1f - gz / 9.5f))
            if (landS) li = max(li, max(0f, 1f - (19 - gz) / 9.5f))
            if (landW) li = max(li, max(0f, 1f - gx / 9.5f))
            if (landE) li = max(li, max(0f, 1f - (19 - gx) / 9.5f))
            if (!hasAnyLand || li < 0.32f) {
                val ch = 0.16f + rng.nextFloat() * 0.16f
                vb.addBox(cx, -0.22f + ch * 0.5f, cz, 0.28f, ch, 0.28f, coralColors[i % coralColors.size])
            }
        }
        vb.addBox(1.8f, -0.18f, 1.4f, 0.65f, 0.32f, 0.55f, 0x455a64)
        vb.addBox(-0.8f, -0.15f, 2.6f, 0.50f, 0.26f, 0.45f, 0x546e7a)
    }

    private fun buildLake(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(1200)
        val useMatch = ms != MatchStyle.NONE
        val landN = if (useMatch) (nb?.n?.isLand ?: true) else true
        val landS = if (useMatch) (nb?.s?.isLand ?: true) else true
        val landW = if (useMatch) (nb?.w?.isLand ?: true) else true
        val landE = if (useMatch) (nb?.e?.isLand ?: true) else true
        val hasAnyLand = landN || landS || landW || landE
        if (plinth) addStandardPlinth(vb, "soil")

        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                var landInfluence = 0f
                val wave = sin(gx * 0.55f + gz * 0.45f) * 0.06f
                if (landN) landInfluence = max(landInfluence, max(0f, 1f - gz / 7.5f))
                if (landS) landInfluence = max(landInfluence, max(0f, 1f - (19 - gz) / 7.5f))
                if (landW) landInfluence = max(landInfluence, max(0f, 1f - gx / 7.5f))
                if (landE) landInfluence = max(landInfluence, max(0f, 1f - (19 - gx) / 7.5f))
                val shoreScore = landInfluence + wave

                if (hasAnyLand && shoreScore > 0.36f) {
                    val rawH = if (shoreScore > 0.65f) 0.42f else 0.28f
                    val rawCol = if (shoreScore > 0.46f) (if (rng.nextFloat() > 0.5f) 0x558b2f else 0x689f38) else 0xb8a882
                    val res = blendCellWithNeighbors(gx, gz, rawH, rawCol, nb, rng, ms, br, VoxelTileId.LAKE)
                    vb.addCell(gx, gz, 0f, res.h, res.col)
                    if (shoreScore < 0.56f && rng.nextFloat() > 0.78f) {
                        vb.addBox(-4.75f + gx * 0.5f, res.h + 0.16f, -4.75f + gz * 0.5f, 0.12f, 0.32f, 0.12f, 0x7cb342)
                    }
                } else {
                    val depth = if (hasAnyLand) min(0.85f, max(0.15f, (0.42f - shoreScore) * 1.8f)) else 0.65f
                    val bedH = max(-0.45f, 0.08f - depth * 0.45f)
                    vb.addCell(gx, gz, -0.45f, bedH, 0x4f6d6a)
                    vb.addCell(gx, gz, bedH, 0.16f, if (depth < 0.38f) 0x29b6f6 else 0x0288d1, transparent = true, opacity = 0.76f)
                    if (hasAnyLand && shoreScore > 0.22f && rng.nextFloat() > 0.85f) {
                        vb.addBox(-4.75f + gx * 0.5f, 0.17f, -4.75f + gz * 0.5f, 0.32f, 0.04f, 0.32f, 0x43a047)
                    }
                }
            }
        }
        if (landN && landW) vb.addBox(-3.5f, 0.48f, -3.5f, 0.55f, 0.28f, 0.48f, 0x7f8c8d)
    }

    private fun buildOcean(vb: VoxelBuilder, plinth: Boolean) {
        val rng = DeterministicRng(505)
        if (plinth) addStandardPlinth(vb, "ocean")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val dx = (gx - 9.5f) / 9.5f
                val dz = (gz - 8.5f) / 9.5f
                val ridge = max(0f, 1.0f - sqrt(dx * dx * 1.1f + dz * dz * 1.2f))
                val bedTop = min(0.04f, -0.48f + ridge * 0.50f)
                val col = if (bedTop > -0.15f) 0x265c82 else if (bedTop > -0.35f) 0x1b4464 else 0x122d46
                vb.addCell(gx, gz, -0.65f, bedTop, col)
                if (rng.nextFloat() > 0.90f) {
                    vb.addCell(gx, gz, bedTop, min(0.11f, bedTop + 0.14f), if (rng.nextFloat() > 0.5f) 0x1b4d3e else 0x3d2c6d)
                }
            }
        }
        vb.addBox(0f, -0.02f, 0f, 10f, 0.36f, 10f, 0x1565c0, transparent = true, opacity = 0.74f)
        vb.recordGroundSurface(0f, 0f, 10f, 10f, 0.16f)
        vb.addBox(-2.6f, 0.17f, -2.2f, 1.2f, 0.04f, 0.16f, 0xe1f5fe)
        vb.addBox(1.8f, 0.17f, -1.5f, 1.5f, 0.04f, 0.16f, 0xe1f5fe)
        vb.addBox(-1.1f, 0.17f, 1.9f, 1.4f, 0.04f, 0.16f, 0xe1f5fe)
        vb.addBox(2.4f, 0.17f, 2.7f, 1.1f, 0.04f, 0.16f, 0xe1f5fe)
    }

    private fun buildCity(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(303)
        if (plinth) addStandardPlinth(vb, "soil")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val res = blendCellWithNeighbors(gx, gz, 0.24f, 0xb5bac0, nb, rng, ms, br)
                vb.addCell(gx, gz, 0f, res.h, res.col)
            }
        }
        vb.addBox(0f, 0.245f, 0.5f, 10f, 0.03f, 1.35f, 0x3b4149)
        vb.addBox(0.5f, 0.245f, 0f, 1.35f, 0.03f, 10f, 0x3b4149)
        var x = -4.2f
        while (x <= 4.2f) {
            if (kotlin.math.abs(x - 0.5f) > 0.9f) vb.addBox(x, 0.265f, 0.5f, 0.42f, 0.015f, 0.07f, 0xeceff1)
            x += 0.9f
        }
        var z = -4.2f
        while (z <= 4.2f) {
            if (kotlin.math.abs(z - 0.5f) > 0.9f) vb.addBox(0.5f, 0.265f, z, 0.07f, 0.015f, 0.42f, 0xeceff1)
            z += 0.9f
        }
        fun addTower(cx: Float, cz: Float, w: Float, d: Float, h: Float, wallCol: Int, winCol: Int, trimCol: Int, spire: Boolean = false) {
            vb.addBox(cx, 0.24f + h * 0.5f, cz, w, h, d, wallCol)
            vb.addBox(cx, 0.24f + h + 0.06f, cz, w + 0.1f, 0.12f, d + 0.1f, trimCol)
            vb.addBox(cx, 0.24f + h + 0.24f, cz, w * 0.55f, 0.28f, d * 0.55f, trimCol)
            if (spire) {
                vb.addBox(cx, 0.24f + h + 0.60f, cz, 0.24f, 0.5f, 0.24f, trimCol)
                vb.addBox(cx, 0.24f + h + 1.15f, cz, 0.07f, 0.65f, 0.07f, 0xcfd8dc)
            }
            val floors = (h / 0.42f).toInt()
            for (f in 0 until floors) {
                val wy = 0.52f + f * 0.42f
                vb.addBox(cx, wy, cz, w + 0.03f, 0.18f, d * 0.76f, winCol)
                vb.addBox(cx, wy, cz, w * 0.76f, 0.18f, d + 0.03f, winCol)
            }
        }
        addTower(-3.4f, -3.3f, 1.5f, 1.5f, 2.8f, 0x9e5a47, 0xcfd8dc, 0x7d4435)
        addTower(-1.4f, -3.4f, 1.6f, 1.5f, 3.6f, 0xd6c3a5, 0x546e7a, 0xb39e7d)
        addTower(2.2f, -3.3f, 1.7f, 1.6f, 4.7f, 0x78909c, 0xb3e5fc, 0x546e7a, true)
        addTower(3.9f, -2.9f, 1.3f, 1.4f, 3.1f, 0xbcaaa4, 0x455a64, 0x8d6e63)
        addTower(-3.5f, -1.3f, 1.4f, 1.5f, 2.2f, 0xb86b52, 0xe0f7fa, 0x8a4b38)
        addTower(-1.4f, -1.4f, 1.4f, 1.4f, 2.5f, 0x607d8b, 0xb2ebf2, 0x455a64)
        addTower(2.4f, -1.2f, 1.5f, 1.4f, 3.3f, 0xc5b49a, 0x455a64, 0x9e8c72)
        addTower(-3.4f, 2.4f, 1.5f, 1.4f, 1.9f, 0xa95c48, 0xeceff1, 0x7d3f30)
        addTower(-1.4f, 2.4f, 1.4f, 1.4f, 1.6f, 0xd7ccc8, 0x455a64, 0xa1887f)
        vb.addBox(2.9f, 0.25f, 2.9f, 3.4f, 0.06f, 3.4f, 0x66bb6a)
        addVoxelTree(vb, 1.9f, 0.28f, 1.9f, 0.55f, 0x43a047, 0x2e7d32)
        addVoxelTree(vb, 3.9f, 0.28f, 3.9f, 0.60f, 0x558b2f, 0x33691e)
    }

    private fun buildAncient(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(1212)
        if (plinth) addStandardPlinth(vb, "sand")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val isRoad = (gx in 9..10) || (gz in 9..10)
                val rawCol = if (isRoad) 0xc8b084 else if ((gx + gz) % 2 == 0) 0xe6d3ab else 0xdcc698
                val res = blendCellWithNeighbors(gx, gz, 0.24f, rawCol, nb, rng, ms, br)
                vb.addCell(gx, gz, 0f, res.h, res.col)
            }
        }
        vb.addBox(-2.4f, 0.40f, -2.5f, 3.6f, 0.32f, 3.0f, 0xd8ccb8)
        vb.addBox(-2.4f, 0.64f, -2.5f, 3.2f, 0.16f, 2.6f, 0xebe3d5)
        vb.addBox(-2.4f, 1.32f, -2.5f, 1.9f, 1.20f, 1.5f, 0xe8dfd0)
        vb.addBox(-2.4f, 0.92f, -1.5f, 0.32f, 0.44f, 0.32f, 0xf9a825)
        var cx = -3.8f
        while (cx <= -1.0f) {
            vb.addBox(cx, 1.32f, -3.6f, 0.22f, 1.20f, 0.22f, 0xf5f0e6)
            vb.addBox(cx, 1.32f, -1.4f, 0.22f, 1.20f, 0.22f, 0xf5f0e6)
            cx += 0.70f
        }
        vb.addBox(-2.4f, 2.02f, -2.5f, 3.4f, 0.20f, 2.8f, 0xc04832)
        vb.addBox(-2.4f, 2.22f, -2.5f, 3.4f, 0.20f, 2.0f, 0xb33f2b)
        vb.addBox(-2.4f, 2.42f, -2.5f, 3.4f, 0.20f, 1.1f, 0xa63624)
        for (r in 0 until 4) {
            val rad = 2.1f - r * 0.38f
            val h = 0.36f + (3 - r) * 0.34f
            for (a in 0 until 16) {
                val ang = (a / 16f) * PI.toFloat() * 2f
                if (ang > 0.5f && ang < 1.6f) continue
                vb.addBox(2.4f + cos(ang) * rad, 0.24f + h * 0.5f, -2.4f + sin(ang) * rad, 0.48f, h, 0.48f, if (r % 2 == 0) 0xd8c39e else 0xc2aa82)
            }
        }
        vb.addBox(-2.5f, 0.28f, 2.4f, 2.4f, 0.12f, 2.4f, 0xd8ccb8)
        vb.addBox(-2.5f, 0.31f, 2.4f, 1.9f, 0.10f, 1.9f, 0x1ca3ec, transparent = true, opacity = 0.78f)
        vb.addBox(-2.5f, 1.25f, 2.4f, 0.38f, 1.85f, 0.38f, 0xe0d2b8)
        vb.addBox(-2.5f, 2.28f, 2.4f, 0.22f, 0.24f, 0.22f, 0xfbc02d)
        val stalls = arrayOf(
            Triple(0xc62828, 1.6f, 1.6f),
            Triple(0x1565c0, 3.2f, 1.6f),
            Triple(0xf9a825, 1.6f, 3.2f),
            Triple(0x2e7d32, 3.2f, 3.2f)
        )
        stalls.forEach { (col, sx, sz) ->
            vb.addBox(sx, 0.44f, sz, 0.95f, 0.40f, 0.75f, 0xb89b72)
            vb.addBox(sx, 0.88f, sz, 1.05f, 0.12f, 0.85f, col)
        }
    }

    private fun buildMedieval(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(1313)
        if (plinth) addStandardPlinth(vb, "soil")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val dx = kotlin.math.abs(gx - 9.5f); val dz = kotlin.math.abs(gz - 9.5f)
                val isSquare = dx < 3.5f && dz < 3.5f
                val isRoad = (gx in 9..10) || (gz in 9..10)
                val isInner = dx < 6.8f && dz < 6.8f
                val rawCol = when {
                    isSquare || isRoad -> if ((gx + gz) % 2 == 0) 0x858a90 else 0x73787e
                    isInner -> if ((gx + gz) % 2 == 0) 0x787e85 else 0x6b7076
                    rng.nextFloat() > 0.5f -> 0x5c9134
                    else -> 0x6da63e
                }
                val res = blendCellWithNeighbors(gx, gz, 0.24f, rawCol, nb, rng, ms, br, VoxelTileId.MEDIEVAL)
                vb.addCell(gx, gz, 0f, res.h, res.col)
            }
        }
        vb.addBox(0f, 1.50f, -2.7f, 2.7f, 2.5f, 2.2f, 0x8b9199)
        vb.addBox(0f, 2.88f, -2.7f, 2.9f, 0.28f, 2.4f, 0x6e747c)
        vb.addBox(0f, 3.45f, -2.7f, 1.25f, 0.95f, 1.25f, 0x7e848c)
        vb.addBox(0f, 4.10f, -2.7f, 1.40f, 0.30f, 1.40f, 0x37474f)
        vb.addBox(0f, 4.42f, -2.7f, 0.85f, 0.35f, 0.85f, 0x455a64)
        arrayOf(-1.25f to -3.55f, 1.25f to -3.55f, -1.25f to -1.85f, 1.25f to -1.85f).forEach { (tx, tz) ->
            vb.addBox(tx, 1.80f, tz, 0.65f, 3.1f, 0.65f, 0x767c84)
            vb.addBox(tx, 3.55f, tz, 0.78f, 0.40f, 0.78f, 0xb73a32)
            vb.addBox(tx, 3.85f, tz, 0.42f, 0.28f, 0.42f, 0x992d26)
        }
        vb.addBox(0f, 4.95f, -2.7f, 0.08f, 0.85f, 0.08f, 0x4e342e)
        vb.addBox(0.30f, 5.18f, -2.7f, 0.52f, 0.32f, 0.06f, 0xc62828)
        vb.addBox(0.30f, 5.18f, -2.7f, 0.16f, 0.14f, 0.08f, 0xfbc02d)
        vb.addBox(0f, 0.68f, -1.58f, 0.58f, 0.85f, 0.10f, 0x4e342e)

        addPitchedBuilding(vb, -3.0f, 0.24f, -2.4f, 1.8f, 1.35f, 1.6f, 0xd8d0c5, 0x37474f, 0x5d4037, false)
        vb.addBox(-3.0f, 2.35f, -2.4f, 0.55f, 1.1f, 0.55f, 0x8b9199)
        vb.addBox(-3.0f, 3.10f, -2.4f, 0.68f, 0.45f, 0.68f, 0x263238)
        vb.addBox(-3.0f, 3.45f, -2.4f, 0.30f, 0.32f, 0.30f, 0x37474f)

        addPitchedBuilding(vb, 3.1f, 0.24f, -2.2f, 1.6f, 1.25f, 1.5f, 0xefe9de, 0xa94438, 0x4e342e, true)
        addPitchedBuilding(vb, -3.1f, 0.24f, 1.2f, 1.7f, 1.20f, 1.5f, 0xe8dfd1, 0xb86b35, 0x3e2723, true)
        addPitchedBuilding(vb, -2.8f, 0.24f, 3.2f, 1.5f, 1.00f, 1.3f, 0xf3ede2, 0x455a64, 0x4e342e, false)
        addPitchedBuilding(vb, 3.1f, 0.24f, 1.1f, 1.7f, 1.25f, 1.5f, 0xefe9de, 0x455a64, 0x4e342e, true)
        addPitchedBuilding(vb, 2.8f, 0.24f, 3.2f, 1.6f, 1.05f, 1.3f, 0xe8dfd1, 0xa94438, 0x3e2723, false)
        vb.addBox(-3.4f, 1.95f, 1.2f, 0.24f, 0.55f, 0.24f, 0x7f8c8d)
        vb.addBox(3.4f, 2.00f, 1.1f, 0.24f, 0.55f, 0.24f, 0x7f8c8d)

        vb.addBox(0f, 0.44f, 0.4f, 0.68f, 0.40f, 0.68f, 0x8c9298)
        vb.addBox(0f, 0.94f, 0.4f, 0.78f, 0.18f, 0.78f, 0x795548)
        vb.addBox(-0.26f, 0.72f, 0.4f, 0.08f, 0.40f, 0.08f, 0x4e342e)
        vb.addBox(0.26f, 0.72f, 0.4f, 0.08f, 0.40f, 0.08f, 0x4e342e)
        arrayOf(
            Triple(0xc62828, -1.2f, 1.6f), Triple(0x1565c0, 1.2f, 1.6f),
            Triple(0xf9a825, -1.2f, 2.9f), Triple(0x2e7d32, 1.2f, 2.9f)
        ).forEach { (col, sx, sz) ->
            vb.addBox(sx, 0.42f, sz, 0.75f, 0.34f, 0.55f, 0x8d6e63)
            vb.addBox(sx, 0.78f, sz, 0.85f, 0.10f, 0.65f, col)
        }
        addVoxelTree(vb, -4.1f, 0.24f, -4.1f, 0.65f, 0x43a047, 0x2e7d32)
        addVoxelTree(vb, 4.1f, 0.24f, -4.0f, 0.60f, 0x558b2f, 0x33691e)
        addVoxelTree(vb, -4.1f, 0.24f, 4.1f, 0.58f, 0x43a047, 0x2e7d32)
        addVoxelTree(vb, 4.1f, 0.24f, 4.1f, 0.62f, 0x66bb6a, 0x388e3c)
    }

    private fun buildHomestead(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(808)
        if (plinth) addStandardPlinth(vb, "soil")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val isCrossPath = (gx in 9..10) || (gz in 9..10)
                val rawCol = if (isCrossPath) 0xb89a70 else if (rng.nextFloat() > 0.5f) 0x7cb342 else 0x8bc34a
                val res = blendCellWithNeighbors(gx, gz, 0.25f, rawCol, nb, rng, ms, br)
                vb.addCell(gx, gz, 0f, res.h, res.col)
            }
        }
        addPitchedBuilding(vb, -2.5f, 0.25f, -2.8f, 2.2f, 1.15f, 1.8f, 0xc5b097, 0x795548, 0x5d4037, false)
        addPitchedBuilding(vb, 2.8f, 0.25f, -2.2f, 2.0f, 1.05f, 1.6f, 0xb8a084, 0x6d4c41, 0x4e342e, true)
        for (r in 0 until 4) {
            vb.addBox(-2.6f, 0.29f, 1.4f + r * 0.72f, 2.6f, 0.08f, 0.38f, 0x5d4037)
            var c = -3.6f
            while (c <= -1.6f) {
                vb.addBox(c, 0.42f, 1.4f + r * 0.72f, 0.24f, 0.20f, 0.24f, if (r % 2 == 0) 0x43a047 else 0x66bb6a)
                c += 0.45f
            }
        }
        addSheep(vb, 2.2f, 0.25f, 1.6f, false)
        addSheep(vb, 3.2f, 0.25f, 2.4f, true)
        vb.addBox(3.5f, 0.43f, 3.6f, 0.45f, 0.36f, 0.45f, 0xe6c255)
    }

    private fun buildWatermill(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(909)
        if (plinth) addStandardPlinth(vb, "soil")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val isCanal = gx in 4..6
                val isPath = (gz in 9..10 && !isCanal)
                if (isCanal) {
                    vb.addCell(gx, gz, 0f, 0.06f, 0x37474f)
                    vb.addCell(gx, gz, 0.06f, 0.22f, 0x29b6f6, transparent = true, opacity = 0.78f)
                } else {
                    val rawCol = if (isPath) 0xc7ab7c else if (rng.nextFloat() > 0.5f) 0x7cb342 else 0x689f38
                    val res = blendCellWithNeighbors(gx, gz, 0.25f, rawCol, nb, rng, ms, br)
                    vb.addCell(gx, gz, 0f, res.h, res.col)
                }
            }
        }
        addPitchedBuilding(vb, -3.5f, 0.25f, -1.6f, 1.7f, 1.15f, 2.0f, 0x95a5a6, 0x795548, 0x5d4037, true)
        addPitchedBuilding(vb, 0.6f, 0.25f, -3.2f, 2.4f, 1.05f, 1.6f, 0xb8a084, 0xd4b45e, 0x6d4c41, false)
        addPitchedBuilding(vb, 3.1f, 0.25f, 1.2f, 1.8f, 0.95f, 2.2f, 0xb8a084, 0xd4b45e, 0x6d4c41, true)
        var wx = -0.5f
        while (wx <= 3.8f) {
            var wz = -1.8f
            while (wz <= -0.4f) {
                vb.addBox(wx, 0.42f, wz, 0.22f, 0.34f, 0.22f, 0xe6c245)
                wz += 0.35f
            }
            wx += 0.35f
        }
    }

    fun buildWaterwheelOnly(vb: VoxelBuilder) {
        vb.addBox(0f, 0f, 0f, 0.22f, 0.22f, 0.45f, 0x4e342e)
        for (a in 0 until 8) {
            val ang = (a / 8f) * PI.toFloat() * 2f
            vb.addBox(0f, cos(ang) * 0.62f, sin(ang) * 0.62f, 0.34f, 0.14f, 0.14f, 0x795548)
        }
    }

    private fun buildRedBarn(vb: VoxelBuilder, nb: NeighborSet?, ms: MatchStyle, br: Int, plinth: Boolean) {
        val rng = DeterministicRng(1010)
        if (plinth) addStandardPlinth(vb, "soil")
        for (gx in 0 until 20) {
            for (gz in 0 until 20) {
                val isTrack = (gx == 9 || gx == 10 || gz == 9 || gz == 10)
                val res = blendCellWithNeighbors(gx, gz, 0.25f, if (isTrack) 0xa88a64 else 0x7cb342, nb, rng, ms, br)
                vb.addCell(gx, gz, 0f, res.h, res.col)
            }
        }
        addPitchedBuilding(vb, -2.4f, 0.25f, -2.7f, 2.6f, 1.25f, 1.9f, 0xb73a32, 0x9aa0a6, 0xf5f5f5, false)
        vb.addBox(-0.8f, 1.10f, -2.7f, 0.72f, 1.70f, 0.72f, 0xcfd8dc)
        addPitchedBuilding(vb, 2.7f, 0.25f, -2.2f, 2.4f, 1.20f, 1.8f, 0xb73a32, 0x9aa0a6, 0xf5f5f5, true)
        vb.addBox(2.7f, 1.05f, -0.7f, 0.68f, 1.60f, 0.68f, 0xcfd8dc)
        var qx = -4.2f
        while (qx <= -1.0f) {
            var qz = 1.0f
            while (qz <= 4.3f) {
                vb.addBox(qx, 0.38f, qz, 0.26f, 0.26f, 0.24f, 0x4e8c31)
                qz += 0.36f
            }
            qx += 0.42f
        }
        qx = 1.0f
        while (qx <= 4.2f) {
            var qz = 1.0f
            while (qz <= 4.3f) {
                vb.addBox(qx, 0.38f, qz, 0.26f, 0.26f, 0.24f, 0x5e9e3c)
                qz += 0.36f
            }
            qx += 0.42f
        }
        vb.addBox(0.0f, 0.48f, 0.0f, 0.62f, 0.30f, 0.42f, 0xd32f2f)
        vb.addBox(-0.15f, 0.72f, 0.0f, 0.32f, 0.24f, 0.36f, 0xd32f2f)
        addCow(vb, 0.4f, 0.25f, -2.5f, false)
    }

    fun buildNeighborBlendSeams(
        vb: VoxelBuilder,
        grid: List<VoxelTileId>,
        cols: Int,
        spacing: Float
    ) {
        val rng = DeterministicRng(9991)
        val half = spacing * 0.5f
        val rows = (grid.size + cols - 1) / cols
        val xOff = (cols - 1) * 0.5f
        val zOff = (rows - 1) * 0.5f
        val coralColors = intArrayOf(0xff6b6b, 0xff9f43, 0xf368e0, 0xfeca57, 0x48dbfb, 0xa29bfe)

        fun addSeamStrip(idA: VoxelTileId, idB: VoxelTileId, xCenter: Float, zCenter: Float, vertical: Boolean) {
            val pA = VoxelProfiles.EDGE_PROFILES[idA] ?: return
            val pB = VoxelProfiles.EDGE_PROFILES[idB] ?: return
            val isWaterSeam = !idA.isLand && !idB.isLand

            for (i in 0 until 20) {
                val along = -4.75f + i * 0.5f
                for (s in -1..1) {
                    val t = (s + 1) / 2.0f
                    val ox = if (vertical) xCenter + s * 0.25f else xCenter + along
                    val oz = if (vertical) zCenter + along else zCenter + s * 0.25f
                    val sx = if (vertical) 0.26f else 0.52f
                    val sz = if (vertical) 0.52f else 0.26f

                    if (isWaterSeam) {
                        if (s == 0 && (idA == VoxelTileId.OCEAN || idB == VoxelTileId.OCEAN || idA == VoxelTileId.COAST || idB == VoxelTileId.COAST)) {
                            val bedTop = -0.34f
                            if (rng.nextFloat() > 0.62f) {
                                val ch = 0.12f + rng.nextFloat() * 0.12f
                                vb.addBox(ox, bedTop + ch * 0.5f, oz, sx * 0.8f, ch, sz * 0.8f, coralColors[rng.nextInt(coralColors.size)])
                            }
                        }
                    } else {
                        val useB = rng.nextFloat() < t
                        val prof = if (useB) pB else pA
                        val hLerp = pA.h * (1f - t) + pB.h * t + (rng.nextFloat() - 0.5f) * 0.06f
                        val h = max(0.16f, round(hLerp / 0.08f) * 0.08f)
                        val col = prof.colors[rng.nextInt(prof.colors.size)]
                        vb.addBox(ox, h * 0.5f, oz, sx, h + 0.03f, sz, col)
                        if (pA.waterY != null && pB.waterY != null && rng.nextFloat() > 0.3f) {
                            val wy = min(pA.waterY, pB.waterY)
                            vb.addBox(ox, wy * 0.5f + 0.02f, oz, sx, wy * 0.7f, sz, 0x26c6da, transparent = true, opacity = 0.74f)
                        }
                    }
                }
            }
        }

        for (idx in grid.indices) {
            val r = idx / cols
            val c = idx % cols
            val x = (c - xOff) * spacing
            val z = (r - zOff) * spacing
            if (c + 1 < cols && idx + 1 < grid.size) {
                addSeamStrip(grid[idx], grid[idx + 1], x + half, z, true)
            }
            if (idx + cols < grid.size) {
                addSeamStrip(grid[idx], grid[idx + cols], x, z + half, false)
            }
        }
    }
}
