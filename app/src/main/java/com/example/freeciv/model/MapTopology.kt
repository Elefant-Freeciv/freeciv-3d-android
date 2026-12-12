package com.example.freeciv.model

import kotlin.math.abs
import kotlin.math.max

/**
 * Coordinates & wrapping helpers matching upstream Freeciv 3.2.7 `common/map.c`
 * for rectangular (topology=0), isometric (TF_ISO=1), hexagonal (TF_HEX=2),
 * and iso-hex (TF_ISO|TF_HEX=3) topologies with WrapX/WrapY.
 */
object MapTopology {
    const val TF_ISO = 1
    const val TF_HEX = 2
    const val WRAP_X = 1
    const val WRAP_Y = 2

    data class GridBounds(
        val centerX: Float,
        val centerZ: Float,
        val spanX: Int,
        val spanZ: Int
    )

    data class StepResult(
        val nextX: Int,
        val nextY: Int,
        val dir8: Int
    )

    fun isIsometric(topologyId: Int): Boolean = (topologyId and (TF_ISO or TF_HEX)) != 0

    fun isHex(topologyId: Int): Boolean = (topologyId and TF_HEX) != 0

    fun nativeToMap(natX: Int, natY: Int, xsize: Int, topologyId: Int): Pair<Int, Int> {
        return if (isIsometric(topologyId)) {
            val odd = natY and 1
            val mx = ((natY + odd) / 2) + natX
            val my = natY - mx + xsize
            mx to my
        } else {
            natX to natY
        }
    }

    fun mapToNative(
        mapX: Int,
        mapY: Int,
        xsize: Int,
        ysize: Int,
        topologyId: Int,
        wrapId: Int
    ): Pair<Int, Int>? {
        if (xsize <= 0 || ysize <= 0) return null
        var nx: Int
        var ny: Int
        if (isIsometric(topologyId)) {
            ny = mapX + mapY - xsize
            val odd = ny and 1
            nx = (2 * mapX - ny - odd) / 2
        } else {
            nx = mapX
            ny = mapY
        }
        if ((wrapId and WRAP_X) != 0) {
            nx = ((nx % xsize) + xsize) % xsize
        } else if (nx !in 0 until xsize) {
            return null
        }
        if ((wrapId and WRAP_Y) != 0) {
            ny = ((ny % ysize) + ysize) % ysize
        } else if (ny !in 0 until ysize) {
            return null
        }
        return nx to ny
    }

    fun nativeToNatural(natX: Int, natY: Int, topologyId: Int): Pair<Int, Int> {
        return if (isIsometric(topologyId)) {
            (2 * natX + (natY and 1)) to natY
        } else {
            natX to natY
        }
    }

    fun naturalToNative(ntlX: Int, ntlY: Int, xsize: Int, ysize: Int, topologyId: Int): Pair<Int, Int> {
        val ny = ntlY.coerceIn(0, max(1, ysize) - 1)
        val nx = if (isIsometric(topologyId)) {
            ((ntlX - (ny and 1)) / 2).coerceIn(0, max(1, xsize) - 1)
        } else {
            ntlX.coerceIn(0, max(1, xsize) - 1)
        }
        return nx to ny
    }

    fun mapGridBounds(xsize: Int, ysize: Int, topologyId: Int): GridBounds {
        val w = max(1, xsize)
        val h = max(1, ysize)
        return if (isIsometric(topologyId)) {
            val minMx = 0
            val maxMx = ((h - 1 + ((h - 1) and 1)) / 2) + (w - 1)
            val minMy = 1
            val maxMy = ((h - 1) - ((h - 1) and 1)) / 2 + w
            GridBounds(
                centerX = (minMx + maxMx) * 0.5f,
                centerZ = (minMy + maxMy) * 0.5f,
                spanX = max(1, maxMx - minMx + 1),
                spanZ = max(1, maxMy - minMy + 1)
            )
        } else {
            GridBounds(
                centerX = (w - 1) * 0.5f,
                centerZ = (h - 1) * 0.5f,
                spanX = w,
                spanZ = h
            )
        }
    }

    fun nearestStep(
        srcX: Int,
        srcY: Int,
        dstX: Int,
        dstY: Int,
        xsize: Int,
        ysize: Int,
        topologyId: Int,
        wrapId: Int
    ): StepResult? {
        if (xsize <= 0 || ysize <= 0 || (srcX == dstX && srcY == dstY)) return null
        val (smx, smy) = nativeToMap(srcX, srcY, xsize, topologyId)
        val minWx = if ((wrapId and WRAP_X) != 0) -1 else 0
        val maxWx = if ((wrapId and WRAP_X) != 0) 1 else 0
        val minWy = if ((wrapId and WRAP_Y) != 0) -1 else 0
        val maxWy = if ((wrapId and WRAP_Y) != 0) 1 else 0

        var bestDx = 0
        var bestDy = 0
        var bestDist2 = Int.MAX_VALUE
        for (wy in minWy..maxWy) {
            for (wx in minWx..maxWx) {
                val (cmx, cmy) = nativeToMap(dstX + wx * xsize, dstY + wy * ysize, xsize, topologyId)
                val cdx = cmx - smx
                val cdy = cmy - smy
                val dist2 = cdx * cdx + cdy * cdy
                if (dist2 < bestDist2) {
                    bestDist2 = dist2
                    bestDx = cdx
                    bestDy = cdy
                }
            }
        }

        var dx = bestDx.coerceIn(-1, 1)
        var dy = bestDy.coerceIn(-1, 1)
        if (isHex(topologyId)) {
            if ((topologyId and TF_ISO) != 0 && ((dx > 0 && dy < 0) || (dx < 0 && dy > 0))) {
                if (abs(bestDx) >= abs(bestDy)) dy = 0 else dx = 0
            } else if ((topologyId and TF_ISO) == 0 && ((dx > 0 && dy > 0) || (dx < 0 && dy < 0))) {
                if (abs(bestDx) >= abs(bestDy)) dy = 0 else dx = 0
            }
        }
        if (dx == 0 && dy == 0) return null

        val nextNative = mapToNative(smx + dx, smy + dy, xsize, ysize, topologyId, wrapId) ?: return null
        val dir8 = when {
            dx < 0 && dy < 0 -> 0 // DIR8_NORTHWEST
            dx == 0 && dy < 0 -> 1 // DIR8_NORTH
            dx > 0 && dy < 0 -> 2 // DIR8_NORTHEAST
            dx < 0 && dy == 0 -> 3 // DIR8_WEST
            dx > 0 && dy == 0 -> 4 // DIR8_EAST
            dx < 0 && dy > 0 -> 5 // DIR8_SOUTHWEST
            dx == 0 && dy > 0 -> 6 // DIR8_SOUTH
            else -> 7 // DIR8_SOUTHEAST
        }
        return StepResult(nextNative.first, nextNative.second, dir8)
    }

    fun hasWrapX(wrapId: Int): Boolean = (wrapId and WRAP_X) != 0

    fun hasWrapY(wrapId: Int): Boolean = (wrapId and WRAP_Y) != 0

    fun wrapNative(natX: Int, natY: Int, xsize: Int, ysize: Int, wrapId: Int): Pair<Int, Int>? {
        if (xsize <= 0 || ysize <= 0) return null
        val nx = if (hasWrapX(wrapId)) {
            ((natX % xsize) + xsize) % xsize
        } else if (natX in 0 until xsize) {
            natX
        } else {
            return null
        }
        val ny = if (hasWrapY(wrapId)) {
            ((natY % ysize) + ysize) % ysize
        } else if (natY in 0 until ysize) {
            natY
        } else {
            return null
        }
        return nx to ny
    }

    fun wrapNativeCoerced(natX: Int, natY: Int, xsize: Int, ysize: Int, wrapId: Int): Pair<Int, Int> {
        val w = max(1, xsize)
        val h = max(1, ysize)
        val nx = if (hasWrapX(wrapId)) ((natX % w) + w) % w else natX.coerceIn(0, w - 1)
        val ny = if (hasWrapY(wrapId)) ((natY % h) + h) % h else natY.coerceIn(0, h - 1)
        return nx to ny
    }

    fun worldPeriodX(xsize: Int, topologyId: Int, spacing: Float): Pair<Float, Float> {
        val w = max(1, xsize).toFloat()
        return if (isIsometric(topologyId)) {
            (w * spacing) to (-w * spacing)
        } else {
            (w * spacing) to 0f
        }
    }

    fun worldPeriodY(ysize: Int, topologyId: Int, spacing: Float): Pair<Float, Float> {
        val h = max(1, ysize).toFloat()
        return if (isIsometric(topologyId)) {
            (h * 0.5f * spacing) to (h * 0.5f * spacing)
        } else {
            0f to (h * spacing)
        }
    }

    fun worldToContinuousNative(
        worldX: Float,
        worldZ: Float,
        xsize: Int,
        ysize: Int,
        topologyId: Int,
        spacing: Float
    ): Pair<Float, Float> {
        val bounds = mapGridBounds(xsize, ysize, topologyId)
        val fmx = (worldX / spacing) + bounds.centerX
        val fmy = (worldZ / spacing) + bounds.centerZ
        return if (isIsometric(topologyId)) {
            val fny = fmx + fmy - max(1, xsize)
            val fnx = (fmx - fmy + max(1, xsize)) * 0.5f
            fnx to fny
        } else {
            fmx to fmy
        }
    }

    fun continuousNativeToWorld(
        fnx: Float,
        fny: Float,
        xsize: Int,
        ysize: Int,
        topologyId: Int,
        spacing: Float
    ): Pair<Float, Float> {
        val bounds = mapGridBounds(xsize, ysize, topologyId)
        val fmx: Float
        val fmy: Float
        if (isIsometric(topologyId)) {
            fmx = fny * 0.5f + fnx
            fmy = fny - fmx + max(1, xsize)
        } else {
            fmx = fnx
            fmy = fny
        }
        return ((fmx - bounds.centerX) * spacing) to ((fmy - bounds.centerZ) * spacing)
    }
}

