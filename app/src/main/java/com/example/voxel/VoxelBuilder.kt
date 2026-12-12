package com.example.voxel

import kotlin.math.max
import kotlin.math.min

/**
 * Interleaved voxel geometry accumulator:
 * Layout per vertex (10 floats): pos(3), normal(3), color(4 RGBA in linear space)
 */
class VoxelMeshData(
    val vertices: FloatArray,
    val indices: IntArray,
    val vertexCount: Int,
    val triangleCount: Int
)

class VoxelMeshAccumulator(initialBoxEstimate: Int = 256) {
    private var vertData = FloatArray(initialBoxEstimate * 24 * 10)
    private var vertCount = 0
    private var idxData = IntArray(initialBoxEstimate * 36)
    private var idxCount = 0

    private fun ensureVertCapacity(extraVerts: Int) {
        val needed = (vertCount + extraVerts) * 10
        if (needed > vertData.size) {
            vertData = vertData.copyOf(max(vertData.size * 2, needed + 2400))
        }
    }

    private fun ensureIdxCapacity(extraIdx: Int) {
        val needed = idxCount + extraIdx
        if (needed > idxData.size) {
            idxData = idxData.copyOf(max(idxData.size * 2, needed + 3600))
        }
    }

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        rgbHex: Int,
        alpha: Float = 1.0f,
        tintMul: Float = 1.0f
    ) {
        if (sx <= 0.0001f || sy <= 0.0001f || sz <= 0.0001f) return
        ensureVertCapacity(24)
        ensureIdxCapacity(36)

        val r = (((rgbHex shr 16) and 0xFF) / 255f) * tintMul
        val g = (((rgbHex shr 8) and 0xFF) / 255f) * tintMul
        val b = ((rgbHex and 0xFF) / 255f) * tintMul

        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz

        // +X face
        emitFace(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, r, g, b, alpha)
        // -X face
        emitFace(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, r, g, b, alpha)
        // +Y face (top)
        emitFace(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, r, g, b, alpha)
        // -Y face (bottom)
        emitFace(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, 0f, -1f, 0f, r, g, b, alpha)
        // +Z face
        emitFace(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, r, g, b, alpha)
        // -Z face
        emitFace(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, r, g, b, alpha)
    }

    private fun emitFace(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float, a: Float
    ) {
        val base = vertCount
        var p = vertCount * 10
        val vd = vertData

        vd[p++] = x0; vd[p++] = y0; vd[p++] = z0; vd[p++] = nx; vd[p++] = ny; vd[p++] = nz; vd[p++] = r; vd[p++] = g; vd[p++] = b; vd[p++] = a
        vd[p++] = x1; vd[p++] = y1; vd[p++] = z1; vd[p++] = nx; vd[p++] = ny; vd[p++] = nz; vd[p++] = r; vd[p++] = g; vd[p++] = b; vd[p++] = a
        vd[p++] = x2; vd[p++] = y2; vd[p++] = z2; vd[p++] = nx; vd[p++] = ny; vd[p++] = nz; vd[p++] = r; vd[p++] = g; vd[p++] = b; vd[p++] = a
        vd[p++] = x3; vd[p++] = y3; vd[p++] = z3; vd[p++] = nx; vd[p++] = ny; vd[p++] = nz; vd[p++] = r; vd[p++] = g; vd[p++] = b; vd[p++] = a
        vertCount += 4

        val id = idxData
        var ip = idxCount
        id[ip++] = base; id[ip++] = base + 1; id[ip++] = base + 2
        id[ip++] = base; id[ip++] = base + 2; id[ip++] = base + 3
        idxCount += 6
    }

    fun mergeFrom(src: VoxelMeshData) {
        if (src.vertexCount == 0) return
        ensureVertCapacity(src.vertexCount)
        ensureIdxCapacity(src.indices.size)
        val baseVert = vertCount
        System.arraycopy(src.vertices, 0, vertData, vertCount * 10, src.vertexCount * 10)
        vertCount += src.vertexCount
        val srcIdx = src.indices
        var ip = idxCount
        for (i in srcIdx.indices) {
            idxData[ip++] = baseVert + srcIdx[i]
        }
        idxCount = ip
    }

    fun maxVertexY(fallback: Float = 0f): Float {
        if (vertCount == 0) return fallback
        var maxY = Float.NEGATIVE_INFINITY
        var p = 1
        val end = vertCount * 10
        while (p < end) {
            val y = vertData[p]
            if (y > maxY) maxY = y
            p += 10
        }
        return if (maxY > Float.NEGATIVE_INFINITY) maxY else fallback
    }

    fun toMeshData(): VoxelMeshData? {
        if (vertCount == 0) return null
        return VoxelMeshData(
            vertices = vertData.copyOf(vertCount * 10),
            indices = idxData.copyOf(idxCount),
            vertexCount = vertCount,
            triangleCount = idxCount / 3
        )
    }
}

class VoxelBuilder(
    private val offsetX: Float = 0f,
    private val offsetY: Float = 0f,
    private val offsetZ: Float = 0f,
    private val scale: Float = 1f,
    private val tintMul: Float = 1f,
    trackGround: Boolean = false
) {
    val solid = VoxelMeshAccumulator(256)
    val water = VoxelMeshAccumulator(64)
    val groundHeights: FloatArray? = if (trackGround) FloatArray(400) { Float.NEGATIVE_INFINITY } else null

    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        rgbHex: Int,
        transparent: Boolean = false,
        opacity: Float = 1.0f
    ) {
        val acc = if (transparent) water else solid
        acc.addBox(
            offsetX + cx * scale,
            offsetY + cy * scale,
            offsetZ + cz * scale,
            sx * scale,
            sy * scale,
            sz * scale,
            rgbHex,
            if (transparent) opacity else 1.0f,
            tintMul
        )
    }

    fun addCell(
        gx: Int, gz: Int,
        yBottom: Float, yTop: Float,
        rgbHex: Int,
        transparent: Boolean = false,
        opacity: Float = 1.0f
    ) {
        val cell = 0.5f
        val cx = -4.75f + gx * cell
        val cz = -4.75f + gz * cell
        val sy = yTop - yBottom
        if (sy <= 0.001f) return
        val gh = groundHeights
        if (gh != null && gx in 0 until 20 && gz in 0 until 20) {
            val idx = gz * 20 + gx
            if (yTop > gh[idx]) gh[idx] = yTop
        }
        addBox(cx, yBottom + sy * 0.5f, cz, cell, sy, cell, rgbHex, transparent, opacity)
    }

    fun recordGroundSurface(cx: Float, cz: Float, sx: Float, sz: Float, yTop: Float) {
        val gh = groundHeights ?: return
        val gx0 = max(0, min(19, kotlin.math.floor((cx - sx * 0.5f + 5f) * 2f + 0.001f).toInt()))
        val gx1 = max(0, min(19, kotlin.math.floor((cx + sx * 0.5f + 5f) * 2f - 0.001f).toInt()))
        val gz0 = max(0, min(19, kotlin.math.floor((cz - sz * 0.5f + 5f) * 2f + 0.001f).toInt()))
        val gz1 = max(0, min(19, kotlin.math.floor((cz + sz * 0.5f + 5f) * 2f - 0.001f).toInt()))
        for (gz in gz0..gz1) {
            val row = gz * 20
            for (gx in gx0..gx1) {
                if (yTop > gh[row + gx]) gh[row + gx] = yTop
            }
        }
    }
}

class DeterministicRng(seedInit: Int) {
    private var state = seedInit.toLong() and 0xFFFFFFFFL

    fun nextFloat(): Float {
        state = (state + 0x6D2B79F5L) and 0xFFFFFFFFL
        var t = state
        t = ((t xor (t ushr 15)) * (t or 1L)) and 0xFFFFFFFFL
        t = (t xor (t + (((t xor (t ushr 7)) * (t or 61L)) and 0xFFFFFFFFL))) and 0xFFFFFFFFL
        val out = ((t xor (t ushr 14)) and 0xFFFFFFFFL)
        return out.toDouble().div(4294967296.0).toFloat()
    }

    fun nextInt(bound: Int): Int = min(bound - 1, (nextFloat() * bound).toInt())
}
