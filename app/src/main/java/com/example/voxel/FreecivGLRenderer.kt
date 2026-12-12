package com.example.voxel

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.example.freeciv.model.MapTopology
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class SceneRenderMode {
    WORLD_MAP,
    CODEX_SINGLE,
    CODEX_GRID_19,
    CODEX_RANDOM_MAP,
    CODEX_UNIT_SOLO
}

enum class TileVisibility {
    UNEXPLORED,
    FOGGED,
    VISIBLE
}

data class RenderTileSpec(
    val x: Int,
    val y: Int,
    val tileId: VoxelTileId,
    val visibility: TileVisibility,
    val extras: Set<VoxelExtraId> = emptySet(),
    val ownerColorHex: Int? = null,
    val hasCity: Boolean = false,
    val cityId: Int? = null,
    val cityName: String? = null,
    val citySize: Int = 0,
    val cityImprovements: List<String> = emptyList(),
    val cityOwnerColorHex: Int? = null
)

data class ProjectedCityBillboard(
    val cityId: Int,
    val tileX: Int,
    val tileY: Int,
    val screenX: Float,
    val screenY: Float,
    val scale: Float
)

data class RenderUnitSpec(
    val id: Int,
    val x: Int,
    val y: Int,
    val unitId: VoxelUnitId,
    val ownerColorHex: Int,
    val isSelected: Boolean = false
)

data class VoxelSceneSnapshot(
    val mode: SceneRenderMode = SceneRenderMode.CODEX_RANDOM_MAP,
    val mapWidth: Int = 6,
    val mapHeight: Int = 6,
    val topologyId: Int = 0,
    val wrapId: Int = 1,
    val tiles: List<RenderTileSpec> = emptyList(),
    val units: List<RenderUnitSpec> = emptyList(),
    val matchStyle: MatchStyle = MatchStyle.FULL,
    val blendRadius: Int = 3,
    val blendNeighbors: Boolean = true,
    val selectedTileX: Int? = null,
    val selectedTileY: Int? = null,
    val codexSingleTile: VoxelTileId = VoxelTileId.MEDIEVAL,
    val codexSingleNeighbors: NeighborSet = NeighborSet(
        n = VoxelTileId.MEADOW, s = VoxelTileId.OCEAN, w = VoxelTileId.FOREST, e = VoxelTileId.OCEAN
    ),
    val codexExtras: Set<VoxelExtraId> = emptySet(),
    val codexUnits: List<VoxelUnitId> = emptyList(),
    val autoRotate: Boolean = false,
    val animateScene: Boolean = true
)

/**
 * Pure GLES 2.0 vertex/index buffer mesh capped below 65,535 vertices so indices use core GL_UNSIGNED_SHORT.
 */
private class GpuMesh(
    vertices: FloatArray,
    vertexFloatsCount: Int,
    indices: ShortArray,
    val indexCount: Int
) {
    var vboId: Int
        private set
    var iboId: Int
        private set
    val triangleCount: Int = indexCount / 3

    init {
        val bufs = IntArray(2)
        GLES20.glGenBuffers(2, bufs, 0)
        vboId = bufs[0]
        iboId = bufs[1]

        if (vboId != 0 && iboId != 0 && vertexFloatsCount > 0 && indexCount > 0) {
            val fb: FloatBuffer = ByteBuffer.allocateDirect(vertexFloatsCount * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(vertices, 0, vertexFloatsCount)
            fb.position(0)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vboId)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, vertexFloatsCount * 4, fb, GLES20.GL_STATIC_DRAW)

            val ib: ShortBuffer = ByteBuffer.allocateDirect(indexCount * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()
                .put(indices, 0, indexCount)
            ib.position(0)

            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, iboId)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, indexCount * 2, ib, GLES20.GL_STATIC_DRAW)

            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        }
    }

    fun release() {
        val v = vboId
        val i = iboId
        vboId = 0
        iboId = 0
        if (v != 0 || i != 0) {
            GLES20.glDeleteBuffers(2, intArrayOf(v, i), 0)
        }
    }
}

private class ChunkedGpuMeshBuilder {
    private val chunks = ArrayList<GpuMesh>(2)
    private var vertData = FloatArray(16_384 * 10)
    private var vertCount = 0
    private var idxData = ShortArray(24_576)
    private var idxCount = 0

    private fun ensureVertCapacity(extraVerts: Int) {
        val needed = (vertCount + extraVerts) * 10
        if (needed > vertData.size) {
            vertData = vertData.copyOf(max(vertData.size * 2, needed + 4096 * 10))
        }
    }

    private fun ensureIdxCapacity(extraIdx: Int) {
        val needed = idxCount + extraIdx
        if (needed > idxData.size) {
            idxData = idxData.copyOf(max(idxData.size * 2, needed + 6144))
        }
    }

    private fun flushChunk() {
        if (vertCount == 0 || idxCount == 0) {
            vertCount = 0
            idxCount = 0
            return
        }
        chunks.add(GpuMesh(vertData, vertCount * 10, idxData, idxCount))
        vertCount = 0
        idxCount = 0
    }

    fun appendShifted(
        src: VoxelMeshData,
        ox: Float = 0f,
        oy: Float = 0f,
        oz: Float = 0f,
        mulR: Float = 1f,
        mulG: Float = 1f,
        mulB: Float = 1f
    ) {
        if (src.vertexCount <= 0 || src.indices.isEmpty()) return
        if (src.vertexCount > MAX_VERTS_PER_CHUNK) {
            // Very rare huge single mesh: split triangle-by-triangle so each chunk stays <= MAX_VERTS_PER_CHUNK
            appendSplitByTriangles(src, ox, oy, oz, mulR, mulG, mulB)
            return
        }
        if (vertCount + src.vertexCount > MAX_VERTS_PER_CHUNK) {
            flushChunk()
        }
        ensureVertCapacity(src.vertexCount)
        ensureIdxCapacity(src.indices.size)

        val baseVert = vertCount
        val srcV = src.vertices
        var dstP = vertCount * 10
        var srcP = 0
        val totalSrcFloats = src.vertexCount * 10
        while (srcP < totalSrcFloats) {
            vertData[dstP++] = srcV[srcP++] + ox
            vertData[dstP++] = srcV[srcP++] + oy
            vertData[dstP++] = srcV[srcP++] + oz
            vertData[dstP++] = srcV[srcP++] // nx
            vertData[dstP++] = srcV[srcP++] // ny
            vertData[dstP++] = srcV[srcP++] // nz
            vertData[dstP++] = srcV[srcP++] * mulR
            vertData[dstP++] = srcV[srcP++] * mulG
            vertData[dstP++] = srcV[srcP++] * mulB
            vertData[dstP++] = srcV[srcP++] // a
        }
        vertCount += src.vertexCount

        val srcI = src.indices
        var ip = idxCount
        for (i in 0 until srcI.size) {
            idxData[ip++] = (baseVert + srcI[i]).toShort()
        }
        idxCount = ip
    }

    private fun appendSplitByTriangles(
        src: VoxelMeshData,
        ox: Float,
        oy: Float,
        oz: Float,
        mulR: Float,
        mulG: Float,
        mulB: Float
    ) {
        val srcV = src.vertices
        val srcI = src.indices
        var i = 0
        while (i + 2 < srcI.size) {
            if (vertCount + 3 > MAX_VERTS_PER_CHUNK) {
                flushChunk()
            }
            ensureVertCapacity(3)
            ensureIdxCapacity(3)
            val base = vertCount
            for (k in 0 until 3) {
                val vi = srcI[i + k] * 10
                var dp = (vertCount + k) * 10
                vertData[dp++] = srcV[vi] + ox
                vertData[dp++] = srcV[vi + 1] + oy
                vertData[dp++] = srcV[vi + 2] + oz
                vertData[dp++] = srcV[vi + 3]
                vertData[dp++] = srcV[vi + 4]
                vertData[dp++] = srcV[vi + 5]
                vertData[dp++] = srcV[vi + 6] * mulR
                vertData[dp++] = srcV[vi + 7] * mulG
                vertData[dp++] = srcV[vi + 8] * mulB
                vertData[dp] = srcV[vi + 9]
                idxData[idxCount + k] = (base + k).toShort()
            }
            vertCount += 3
            idxCount += 3
            i += 3
        }
    }

    fun build(): List<GpuMesh> {
        flushChunk()
        return chunks
    }

    companion object {
        private const val MAX_VERTS_PER_CHUNK = 56_000
    }
}

private class CachedCpuPair(
    val solid: VoxelMeshData?,
    val water: VoxelMeshData?,
    val groundHeights: FloatArray? = null,
    val plazaY: Float = 0.27f,
    val peakY: Float = 0f
)

private data class TileProtoKey(
    val tileId: VoxelTileId,
    val n: VoxelTileId?,
    val e: VoxelTileId?,
    val s: VoxelTileId?,
    val w: VoxelTileId?,
    val matchStyle: MatchStyle,
    val blendRadius: Int
)

private data class ExtraProtoKey(
    val extraId: VoxelExtraId,
    val baseYLevel: Int // 0 = ocean, 1 = hills/mountains, 2 = standard
)

private data class UnitProtoKey(
    val unitId: VoxelUnitId,
    val ownerColorHex: Int
)

private data class CityProtoKey(
    val tileKey: TileProtoKey,
    val citySize: Int,
    val improvements: List<String>,
    val ownerColorHex: Int?
)

private data class CityWorldAnchor(
    val cityId: Int,
    val tileX: Int,
    val tileY: Int,
    val worldX: Float,
    val worldY: Float,
    val worldZ: Float
)

private class WorldSector(
    val sx: Int,
    val sy: Int,
    val signature: Long,
    val centerX: Float,
    val centerZ: Float,
    val radius: Float,
    val solidMeshes: List<GpuMesh>,
    val waterMeshes: List<GpuMesh>,
    val waterwheelPositions: List<Pair<Float, Float>>,
    val triangleCount: Int
) {
    fun release() {
        solidMeshes.forEach { it.release() }
        waterMeshes.forEach { it.release() }
    }
}

private class UnitDrawItem(
    val meshes: List<GpuMesh>,
    val x: Float,
    val y: Float,
    val z: Float,
    val scale: Float,
    val pedR: Float,
    val pedG: Float,
    val pedB: Float,
    val hasRotor: Boolean
)

class FreecivGLRenderer(
    private val onStatsUpdated: ((meshes: Int, triangles: Int) -> Unit)? = null,
    private val onCityBillboardsUpdated: ((List<ProjectedCityBillboard>) -> Unit)? = null
) : GLSurfaceView.Renderer {

    private var programId = 0
    private var uVpLoc = -1
    private var uOffsetScaleLoc = -1
    private var uTintLoc = -1
    private var uRotLoc = -1

    // CPU prototype geometry caches (reused across sector updates with zero GL leaks)
    private val tileCpuCache = HashMap<TileProtoKey, CachedCpuPair>(128)
    private val extraCpuCache = HashMap<ExtraProtoKey, CachedCpuPair>(32)
    private val cityCpuCache = HashMap<CityProtoKey, CachedCpuPair>(32)
    private var shroudCpuData: VoxelMeshData? = null
    private var borderCpuData: VoxelMeshData? = null

    // Shared prototype GPU meshes
    private val unitGpuCache = HashMap<UnitProtoKey, List<GpuMesh>>(32)
    private var pedestalMeshes: List<GpuMesh> = emptyList()
    private var selectionMeshes: List<GpuMesh> = emptyList()
    private var waterwheelMeshes: List<GpuMesh> = emptyList()
    private var heliRotorMeshes: List<GpuMesh> = emptyList()

    // Spatial 4x4 tile sectors for WORLD_MAP
    private val worldSectors = HashMap<Long, WorldSector>(64)
    private var sectorCacheTopologyKey: Long = Long.MIN_VALUE
    private var unitDrawItems: List<UnitDrawItem> = emptyList()
    private var selectedBorderBasePos: Triple<Float, Float, Float>? = null
    private var cityWorldAnchors: List<CityWorldAnchor> = emptyList()
    private var lastEmittedBillboards: List<ProjectedCityBillboard> = emptyList()
    @Volatile private var billboardsDirty = true

    // Non-WORLD_MAP showcase meshes
    private var codexSolidMeshes: List<GpuMesh> = emptyList()
    private var codexWaterMeshes: List<GpuMesh> = emptyList()
    private val codexAnimEntries = mutableListOf<CodexAnimEntry>()

    private data class CodexAnimEntry(
        val meshes: List<GpuMesh>,
        val x: Float,
        val y: Float,
        val z: Float,
        val scale: Float,
        val rotAxis: Int
    )

    private val pendingSnapshot = AtomicReference<VoxelSceneSnapshot?>(null)
    @Volatile private var lastSubmittedSnapshot: VoxelSceneSnapshot? = null
    @Volatile private var activeSnapshot = VoxelSceneSnapshot()
    @Volatile private var statsDirty = true

    // Camera spherical orbit state (synchronized for touch + GL thread)
    private val camLock = Any()
    private var targetX = 0f
    private var targetY = 0.6f
    private var targetZ = 0f
    private var desiredTargetX = 0f
    private var desiredTargetY = 0.6f
    private var desiredTargetZ = 0f

    private var camDistance = 38f
    private var desiredDistance = 38f
    private var camTheta = (PI * 0.25).toFloat() // 45 deg isometric azimuth
    private var desiredTheta = (PI * 0.25).toFloat()
    private var camPhi = 0.88f // isometric tilt from +Y
    private var desiredPhi = 0.88f

    private var viewWidth = 1
    private var viewHeight = 1
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val drawVpMatrix = FloatArray(16)
    private var drawViewW = 1
    private var drawViewH = 1
    private val projVecIn = FloatArray(4)
    private val projVecOut = FloatArray(4)

    private var startTimeNs = System.nanoTime()

    fun submitSnapshot(snapshot: VoxelSceneSnapshot) {
        if (snapshot === lastSubmittedSnapshot) return
        lastSubmittedSnapshot = snapshot
        pendingSnapshot.set(snapshot)
    }

    private fun currentSpacing(snap: VoxelSceneSnapshot = activeSnapshot): Float =
        if (snap.blendNeighbors) 10.0f else 11.4f

    fun panByScreenDelta(dx: Float, dy: Float) {
        synchronized(camLock) {
            val factor = camDistance * 0.00145f
            val rightX = cos(camTheta)
            val rightZ = -sin(camTheta)
            val fwdX = -sin(camTheta)
            val fwdZ = -cos(camTheta)
            desiredTargetX += (-dx * rightX - dy * fwdX) * factor
            desiredTargetZ += (-dx * rightZ - dy * fwdZ) * factor

            val snap = activeSnapshot
            if (snap.mode == SceneRenderMode.WORLD_MAP) {
                clampNonWrappedDesiredLocked(snap)
            } else {
                val bounds = MapTopology.mapGridBounds(snap.mapWidth, snap.mapHeight, snap.topologyId)
                val halfW = max(10f, bounds.spanX * 5.4f)
                val halfH = max(10f, bounds.spanZ * 5.4f)
                desiredTargetX = desiredTargetX.coerceIn(-halfW, halfW)
                desiredTargetZ = desiredTargetZ.coerceIn(-halfH, halfH)
            }
        }
    }

    fun orbitByDelta(dTheta: Float, dPhi: Float) {
        synchronized(camLock) {
            desiredTheta += dTheta
            desiredPhi = (desiredPhi + dPhi).coerceIn(0.28f, 1.38f)
        }
    }

    fun zoomByScale(scaleFactor: Float) {
        if (scaleFactor <= 0.01f) return
        synchronized(camLock) {
            desiredDistance = (desiredDistance / scaleFactor).coerceIn(9f, 220f)
        }
    }

    fun focusOnWorldTile(
        tileX: Int,
        tileY: Int,
        mapWidth: Int,
        mapHeight: Int,
        topologyId: Int = 0,
        spacing: Float = 10f
    ) {
        synchronized(camLock) {
            val snap = activeSnapshot
            val w = max(1, mapWidth)
            val h = max(1, mapHeight)
            val wrapId = snap.wrapId
            val (mx, my) = MapTopology.nativeToMap(tileX, tileY, w, topologyId)
            val bounds = MapTopology.mapGridBounds(w, h, topologyId)
            val baseOx = (mx - bounds.centerX) * spacing
            val baseOz = (my - bounds.centerZ) * spacing

            val (pxX, pxZ) = MapTopology.worldPeriodX(w, topologyId, spacing)
            val (pyX, pyZ) = MapTopology.worldPeriodY(h, topologyId, spacing)
            val wxRange = if (MapTopology.hasWrapX(wrapId)) -1..1 else 0..0
            val wyRange = if (MapTopology.hasWrapY(wrapId)) -1..1 else 0..0

            var bestX = baseOx
            var bestZ = baseOz
            var bestDist2 = Float.MAX_VALUE
            for (wy in wyRange) {
                for (wx in wxRange) {
                    val cx = baseOx + wx * pxX + wy * pyX
                    val cz = baseOz + wx * pxZ + wy * pyZ
                    val dx = cx - targetX
                    val dz = cz - targetZ
                    val d2 = dx * dx + dz * dz
                    if (d2 < bestDist2) {
                        bestDist2 = d2
                        bestX = cx
                        bestZ = cz
                    }
                }
            }
            desiredTargetX = bestX
            desiredTargetZ = bestZ
            desiredTargetY = 0.6f
        }
    }

    fun resetIsometricCamera(mode: SceneRenderMode, mapW: Int = 6, mapH: Int = 6, topologyId: Int = 0) {
        synchronized(camLock) {
            desiredTargetX = 0f
            desiredTargetZ = 0f
            desiredTargetY = if (mode == SceneRenderMode.CODEX_SINGLE || mode == SceneRenderMode.CODEX_UNIT_SOLO) 0.8f else 0f
            desiredTheta = (PI * 0.25).toFloat()
            desiredPhi = 0.88f
            val bounds = MapTopology.mapGridBounds(mapW, mapH, topologyId)
            desiredDistance = when (mode) {
                SceneRenderMode.CODEX_SINGLE, SceneRenderMode.CODEX_UNIT_SOLO -> 20.5f
                SceneRenderMode.CODEX_GRID_19 -> 62f
                SceneRenderMode.CODEX_RANDOM_MAP -> 74f
                SceneRenderMode.WORLD_MAP -> min(115f, max(34f, max(bounds.spanX, bounds.spanZ) * 5.5f))
            }
            statsDirty = true
        }
    }

    private fun clampNonWrappedDesiredLocked(snap: VoxelSceneSnapshot) {
        val w = max(1, snap.mapWidth)
        val h = max(1, snap.mapHeight)
        val wrapX = MapTopology.hasWrapX(snap.wrapId)
        val wrapY = MapTopology.hasWrapY(snap.wrapId)
        if (wrapX && wrapY) return

        val spacing = currentSpacing(snap)
        val (fnx, fny) = MapTopology.worldToContinuousNative(
            desiredTargetX, desiredTargetZ, w, h, snap.topologyId, spacing
        )
        val clampedX = if (wrapX) fnx else fnx.coerceIn(0f, max(0f, (w - 1).toFloat()))
        val clampedY = if (wrapY) fny else fny.coerceIn(0f, max(0f, (h - 1).toFloat()))
        if (clampedX != fnx || clampedY != fny) {
            val (wx, wz) = MapTopology.continuousNativeToWorld(
                clampedX, clampedY, w, h, snap.topologyId, spacing
            )
            desiredTargetX = wx
            desiredTargetZ = wz
        }
    }

    private fun wrapCameraTargetLocked(snap: VoxelSceneSnapshot) {
        if (snap.mode != SceneRenderMode.WORLD_MAP) return
        val w = max(1, snap.mapWidth)
        val h = max(1, snap.mapHeight)
        val wrapX = MapTopology.hasWrapX(snap.wrapId)
        val wrapY = MapTopology.hasWrapY(snap.wrapId)
        if (!wrapX && !wrapY) return

        val spacing = currentSpacing(snap)
        val (tFnx, tFny) = MapTopology.worldToContinuousNative(
            targetX, targetZ, w, h, snap.topologyId, spacing
        )

        var shiftX = 0f
        var shiftZ = 0f
        if (wrapX) {
            val wx = floor(tFnx / w.toFloat()).toInt()
            if (wx != 0) {
                val (pxX, pxZ) = MapTopology.worldPeriodX(w, snap.topologyId, spacing)
                shiftX += wx * pxX
                shiftZ += wx * pxZ
            }
        }
        if (wrapY) {
            val wy = floor(tFny / h.toFloat()).toInt()
            if (wy != 0) {
                val (pyX, pyZ) = MapTopology.worldPeriodY(h, snap.topologyId, spacing)
                shiftX += wy * pyX
                shiftZ += wy * pyZ
            }
        }
        if (shiftX != 0f || shiftZ != 0f) {
            targetX -= shiftX
            targetZ -= shiftZ
            desiredTargetX -= shiftX
            desiredTargetZ -= shiftZ
        }
    }

    fun pickTileAtScreen(screenX: Float, screenY: Float): Pair<Int, Int>? {
        val snap = activeSnapshot
        if (snap.mode != SceneRenderMode.WORLD_MAP && snap.mode != SceneRenderMode.CODEX_RANDOM_MAP) return null

        val invVp = FloatArray(16)
        val snapVp: FloatArray
        val w: Int
        val h: Int
        synchronized(camLock) {
            w = max(1, viewWidth)
            h = max(1, viewHeight)
            snapVp = vpMatrix.copyOf()
        }
        if (!Matrix.invertM(invVp, 0, snapVp, 0)) return null

        val ndcX = (2f * screenX) / w - 1f
        val ndcY = 1f - (2f * screenY) / h

        val nearPt = floatArrayOf(ndcX, ndcY, -1f, 1f)
        val farPt = floatArrayOf(ndcX, ndcY, 1f, 1f)
        val nearWorld = FloatArray(4)
        val farWorld = FloatArray(4)
        Matrix.multiplyMV(nearWorld, 0, invVp, 0, nearPt, 0)
        Matrix.multiplyMV(farWorld, 0, invVp, 0, farPt, 0)

        if (nearWorld[3] == 0f || farWorld[3] == 0f) return null
        val nx = nearWorld[0] / nearWorld[3]; val ny = nearWorld[1] / nearWorld[3]; val nz = nearWorld[2] / nearWorld[3]
        val fx = farWorld[0] / farWorld[3]; val fy = farWorld[1] / farWorld[3]; val fz = farWorld[2] / farWorld[3]

        val dy = fy - ny
        if (abs(dy) < 1e-5f) return null
        val t = (0.25f - ny) / dy
        if (t < 0f) return null

        val hitX = nx + (fx - nx) * t
        val hitZ = nz + (fz - nz) * t

        val spacing = currentSpacing(snap)
        if (snap.mode == SceneRenderMode.WORLD_MAP) {
            val bounds = MapTopology.mapGridBounds(snap.mapWidth, snap.mapHeight, snap.topologyId)
            val mx = floor((hitX / spacing) + bounds.centerX + 0.5f).toInt()
            val my = floor((hitZ / spacing) + bounds.centerZ + 0.5f).toInt()
            return MapTopology.mapToNative(mx, my, snap.mapWidth, snap.mapHeight, snap.topologyId, snap.wrapId)
        }
        val gx = floor((hitX / spacing) + (snap.mapWidth * 0.5f)).toInt()
        val gy = floor((hitZ / spacing) + (snap.mapHeight * 0.5f)).toInt()
        if (gx in 0 until snap.mapWidth && gy in 0 until snap.mapHeight) {
            return gx to gy
        }
        return null
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        clearMeshRefsOnContextCreated()

        GLES20.glClearColor(0.91f, 0.90f, 0.87f, 1.0f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)

        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram()
        GLES20.glAttachShader(programId, vs)
        GLES20.glAttachShader(programId, fs)
        GLES20.glBindAttribLocation(programId, 0, "aPos")
        GLES20.glBindAttribLocation(programId, 1, "aNormal")
        GLES20.glBindAttribLocation(programId, 2, "aColor")
        GLES20.glLinkProgram(programId)
        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(programId, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            Log.e("FreecivGLRenderer", "Program link failed: ${GLES20.glGetProgramInfoLog(programId)}")
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        if (programId != 0) {
            uVpLoc = GLES20.glGetUniformLocation(programId, "uVP")
            uOffsetScaleLoc = GLES20.glGetUniformLocation(programId, "uOffsetScale")
            uTintLoc = GLES20.glGetUniformLocation(programId, "uTint")
            uRotLoc = GLES20.glGetUniformLocation(programId, "uLocalRot")
        }

        ensureSharedStaticMeshes()
        startTimeNs = System.nanoTime()
        if (pendingSnapshot.get() == null) {
            pendingSnapshot.set(activeSnapshot)
        }
        statsDirty = true
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        synchronized(camLock) {
            viewWidth = width
            viewHeight = height
        }
        GLES20.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 36f, aspect, 1.5f, 700f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val next = pendingSnapshot.getAndSet(null)
        if (next != null) {
            activeSnapshot = next
            prepareSceneForSnapshot(next)
            statsDirty = true
        }

        val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).toFloat()
        val snap = activeSnapshot

        val curTargetX: Float
        val curTargetZ: Float
        val curCamDist: Float
        synchronized(camLock) {
            if (snap.autoRotate) {
                desiredTheta += 0.0055f
            }
            targetX += (desiredTargetX - targetX) * 0.18f
            targetY += (desiredTargetY - targetY) * 0.18f
            targetZ += (desiredTargetZ - targetZ) * 0.18f
            camDistance += (desiredDistance - camDistance) * 0.18f
            camTheta += (desiredTheta - camTheta) * 0.22f
            camPhi += (desiredPhi - camPhi) * 0.22f

            wrapCameraTargetLocked(snap)

            curTargetX = targetX
            curTargetZ = targetZ
            curCamDist = camDistance

            val sinPhi = sin(camPhi)
            val eyeX = targetX + camDistance * sinPhi * sin(camTheta)
            val eyeY = targetY + camDistance * cos(camPhi)
            val eyeZ = targetZ + camDistance * sinPhi * cos(camTheta)

            Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, targetX, targetY, targetZ, 0f, 1f, 0f)
            Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
            System.arraycopy(vpMatrix, 0, drawVpMatrix, 0, 16)
            drawViewW = max(1, viewWidth)
            drawViewH = max(1, viewHeight)
        }

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (programId == 0) return

        GLES20.glUseProgram(programId)
        if (uVpLoc >= 0) GLES20.glUniformMatrix4fv(uVpLoc, 1, false, drawVpMatrix, 0)
        if (uRotLoc >= 0) GLES20.glUniform3f(uRotLoc, 0f, 0f, 0f)

        val animT = if (snap.animateScene) elapsedSec else 0f

        if (snap.mode != SceneRenderMode.WORLD_MAP) {
            drawCodexFrame(snap, animT)
        } else {
            drawWorldMapFrame(snap, curTargetX, curTargetZ, curCamDist, animT)
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawCodexFrame(snap: VoxelSceneSnapshot, animT: Float) {
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        if (uOffsetScaleLoc >= 0) GLES20.glUniform4f(uOffsetScaleLoc, 0f, 0f, 0f, 1f)
        if (uTintLoc >= 0) GLES20.glUniform4f(uTintLoc, 1f, 1f, 1f, 1f)
        if (uRotLoc >= 0) GLES20.glUniform3f(uRotLoc, 0f, 0f, 0f)

        var drawCalls = 0
        var totalTris = 0
        for (i in 0 until codexSolidMeshes.size) {
            val m = codexSolidMeshes[i]
            drawGpuMesh(m)
            drawCalls++
            totalTris += m.triangleCount
        }

        for (i in 0 until codexAnimEntries.size) {
            val e = codexAnimEntries[i]
            if (uOffsetScaleLoc >= 0) GLES20.glUniform4f(uOffsetScaleLoc, e.x, e.y, e.z, e.scale)
            if (uRotLoc >= 0) {
                if (e.rotAxis == 0) {
                    GLES20.glUniform3f(uRotLoc, animT * 1.1f, 0f, 0f)
                } else {
                    GLES20.glUniform3f(uRotLoc, 0f, animT * 10.0f, 0f)
                }
            }
            for (j in 0 until e.meshes.size) {
                val m = e.meshes[j]
                drawGpuMesh(m)
                drawCalls++
                totalTris += m.triangleCount
            }
        }

        if (codexWaterMeshes.isNotEmpty()) {
            if (uOffsetScaleLoc >= 0) GLES20.glUniform4f(uOffsetScaleLoc, 0f, 0f, 0f, 1f)
            if (uRotLoc >= 0) GLES20.glUniform3f(uRotLoc, 0f, 0f, 0f)
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            for (i in 0 until codexWaterMeshes.size) {
                val m = codexWaterMeshes[i]
                drawGpuMesh(m)
                drawCalls++
                totalTris += m.triangleCount
            }
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        if (statsDirty) {
            statsDirty = false
            onStatsUpdated?.invoke(drawCalls, totalTris)
        }
        if (billboardsDirty || lastEmittedBillboards.isNotEmpty()) {
            billboardsDirty = false
            lastEmittedBillboards = emptyList()
            onCityBillboardsUpdated?.invoke(emptyList())
        }
    }

    private fun drawWorldMapFrame(
        snap: VoxelSceneSnapshot,
        centerX: Float,
        centerZ: Float,
        camDist: Float,
        animT: Float
    ) {
        val w = max(1, snap.mapWidth)
        val h = max(1, snap.mapHeight)
        val spacing = currentSpacing(snap)
        val (pxX, pxZ) = MapTopology.worldPeriodX(w, snap.topologyId, spacing)
        val (pyX, pyZ) = MapTopology.worldPeriodY(h, snap.topologyId, spacing)
        val wrapX = MapTopology.hasWrapX(snap.wrapId)
        val wrapY = MapTopology.hasWrapY(snap.wrapId)

        val viewRadius = max(56f, camDist * 1.48f + 26f)
        val periodXLen = max(10f, hypot(pxX.toDouble(), pxZ.toDouble()).toFloat())
        val periodYLen = max(10f, hypot(pyX.toDouble(), pyZ.toDouble()).toFloat())
        val rangeX = if (wrapX) ceil(viewRadius / periodXLen).toInt().coerceIn(1, 3) else 0
        val rangeY = if (wrapY) ceil(viewRadius / periodYLen).toInt().coerceIn(1, 3) else 0

        // Collect visible sectors (sector + wrapped shift)
        val visibleSectors = ArrayList<Pair<WorldSector, Pair<Float, Float>>>(24)
        for (wy in -rangeY..rangeY) {
            for (wx in -rangeX..rangeX) {
                val shiftX = wx * pxX + wy * pyX
                val shiftZ = wx * pxZ + wy * pyZ
                for (sector in worldSectors.values) {
                    val cx = sector.centerX + shiftX
                    val cz = sector.centerZ + shiftZ
                    val limit = viewRadius + sector.radius
                    if (abs(cx - centerX) <= limit && abs(cz - centerZ) <= limit) {
                        visibleSectors.add(sector to (shiftX to shiftZ))
                    }
                }
            }
        }

        var drawCalls = 0
        var totalTris = 0

        // 1. Solid terrain, improvements, borders & shroud (one draw call per visible 4x4 sector)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_POLYGON_OFFSET_FILL)
        GLES20.glPolygonOffset(1.0f, 1.0f)
        if (uTintLoc >= 0) GLES20.glUniform4f(uTintLoc, 1f, 1f, 1f, 1f)
        if (uRotLoc >= 0) GLES20.glUniform3f(uRotLoc, 0f, 0f, 0f)

        for (i in 0 until visibleSectors.size) {
            val (sector, shift) = visibleSectors[i]
            if (uOffsetScaleLoc >= 0) GLES20.glUniform4f(uOffsetScaleLoc, shift.first, 0f, shift.second, 1f)
            for (mIdx in 0 until sector.solidMeshes.size) {
                val m = sector.solidMeshes[mIdx]
                drawGpuMesh(m)
                drawCalls++
                totalTris += m.triangleCount
            }
        }
        GLES20.glDisable(GLES20.GL_POLYGON_OFFSET_FILL)

        // 2. Waterwheels inside visible sectors
        if (waterwheelMeshes.isNotEmpty()) {
            if (uTintLoc >= 0) GLES20.glUniform4f(uTintLoc, 1f, 1f, 1f, 1f)
            if (uRotLoc >= 0) GLES20.glUniform3f(uRotLoc, animT * 1.1f, 0f, 0f)
            for (i in 0 until visibleSectors.size) {
                val (sector, shift) = visibleSectors[i]
                for (wIdx in 0 until sector.waterwheelPositions.size) {
                    val (wxPos, wzPos) = sector.waterwheelPositions[wIdx]
                    val ox = wxPos + shift.first
                    val oz = wzPos + shift.second
                    if (abs(ox - centerX) > viewRadius || abs(oz - centerZ) > viewRadius) continue
                    if (uOffsetScaleLoc >= 0) GLES20.glUniform4f(uOffsetScaleLoc, ox, 0.65f, oz, 1f)
                    for (m in waterwheelMeshes) {
                        drawGpuMesh(m)
                        drawCalls++
                        totalTris += m.triangleCount
                    }
                }
            }
        }

        // 3. Units, nation pedestals, and helicopter rotors across visible wrapped sectors
        for (wy in -rangeY..rangeY) {
            for (wx in -rangeX..rangeX) {
                val shiftX = wx * pxX + wy * pyX
                val shiftZ = wx * pxZ + wy * pyZ
                for (i in 0 until unitDrawItems.size) {
                    val u = unitDrawItems[i]
                    val ox = u.x + shiftX
                    val oz = u.z + shiftZ
                    if (abs(ox - centerX) > viewRadius || abs(oz - centerZ) > viewRadius) continue

                    if (uOffsetScaleLoc >= 0) GLES20.glUniform4f(uOffsetScaleLoc, ox, u.y, oz, u.scale)
                    if (uTintLoc >= 0) GLES20.glUniform4f(uTintLoc, 1f, 1f, 1f, 1f)
                    if (uRotLoc >= 0) GLES20.glUniform3f(uRotLoc, 0f, 0f, 0f)
                    for (m in u.meshes) {
                        drawGpuMesh(m)
                        drawCalls++
                        totalTris += m.triangleCount
                    }

                    if (uTintLoc >= 0) GLES20.glUniform4f(uTintLoc, u.pedR, u.pedG, u.pedB, 1f)
                    for (m in pedestalMeshes) {
                        drawGpuMesh(m)
                        drawCalls++
                        totalTris += m.triangleCount
                    }

                    if (u.hasRotor && heliRotorMeshes.isNotEmpty()) {
                        if (uOffsetScaleLoc >= 0) {
                            GLES20.glUniform4f(
                                uOffsetScaleLoc, ox, u.y + 0.54f * u.scale, oz + 0.10f * u.scale, u.scale
                            )
                        }
                        if (uTintLoc >= 0) GLES20.glUniform4f(uTintLoc, 1f, 1f, 1f, 1f)
                        if (uRotLoc >= 0) GLES20.glUniform3f(uRotLoc, 0f, animT * 10.0f, 0f)
                        for (m in heliRotorMeshes) {
                            drawGpuMesh(m)
                            drawCalls++
                            totalTris += m.triangleCount
                        }
                    }
                }
            }
        }

        // 4. Golden selection border highlight
        val sel = selectedBorderBasePos
        if (sel != null && selectionMeshes.isNotEmpty()) {
            val pulse = if (snap.animateScene) 0.90f + 0.18f * sin(animT * 3.8f) else 1f
            if (uTintLoc >= 0) GLES20.glUniform4f(uTintLoc, pulse, pulse, pulse, 1f)
            if (uRotLoc >= 0) GLES20.glUniform3f(uRotLoc, 0f, 0f, 0f)
            for (wy in -rangeY..rangeY) {
                for (wx in -rangeX..rangeX) {
                    val ox = sel.first + wx * pxX + wy * pyX
                    val oz = sel.third + wx * pxZ + wy * pyZ
                    if (abs(ox - centerX) > viewRadius || abs(oz - centerZ) > viewRadius) continue
                    if (uOffsetScaleLoc >= 0) GLES20.glUniform4f(uOffsetScaleLoc, ox, sel.second, oz, 1f)
                    for (m in selectionMeshes) {
                        drawGpuMesh(m)
                        drawCalls++
                        totalTris += m.triangleCount
                    }
                }
            }
        }

        // 5. Translucent water pass across visible sectors
        var hasWater = false
        for (i in 0 until visibleSectors.size) {
            if (visibleSectors[i].first.waterMeshes.isNotEmpty()) {
                hasWater = true
                break
            }
        }
        if (hasWater) {
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            if (uTintLoc >= 0) GLES20.glUniform4f(uTintLoc, 1f, 1f, 1f, 1f)
            if (uRotLoc >= 0) GLES20.glUniform3f(uRotLoc, 0f, 0f, 0f)
            for (i in 0 until visibleSectors.size) {
                val (sector, shift) = visibleSectors[i]
                if (sector.waterMeshes.isEmpty()) continue
                if (uOffsetScaleLoc >= 0) GLES20.glUniform4f(uOffsetScaleLoc, shift.first, 0f, shift.second, 1f)
                for (mIdx in 0 until sector.waterMeshes.size) {
                    val m = sector.waterMeshes[mIdx]
                    drawGpuMesh(m)
                    drawCalls++
                    totalTris += m.triangleCount
                }
            }
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        if (statsDirty) {
            statsDirty = false
            onStatsUpdated?.invoke(drawCalls, totalTris)
        }

        emitCityBillboards(
            camDist = camDist,
            centerX = centerX,
            centerZ = centerZ,
            viewRadius = viewRadius,
            rangeX = rangeX,
            rangeY = rangeY,
            pxX = pxX,
            pxZ = pxZ,
            pyX = pyX,
            pyZ = pyZ
        )
    }

    private fun emitCityBillboards(
        camDist: Float,
        centerX: Float,
        centerZ: Float,
        viewRadius: Float,
        rangeX: Int,
        rangeY: Int,
        pxX: Float,
        pxZ: Float,
        pyX: Float,
        pyZ: Float
    ) {
        val cb = onCityBillboardsUpdated ?: return
        val anchors = cityWorldAnchors
        if (anchors.isEmpty()) {
            if (billboardsDirty || lastEmittedBillboards.isNotEmpty()) {
                billboardsDirty = false
                lastEmittedBillboards = emptyList()
                cb(emptyList())
            }
            return
        }

        val vw = drawViewW.toFloat()
        val vh = drawViewH.toFloat()
        val halfW = vw * 0.5f
        val halfH = vh * 0.5f
        val scale = (36f / max(14f, camDist)).coerceIn(0.76f, 1.05f)

        val bestByCity = HashMap<Int, Pair<ProjectedCityBillboard, Float>>(anchors.size)
        for (i in 0 until anchors.size) {
            val anchor = anchors[i]
            for (wy in -rangeY..rangeY) {
                for (wx in -rangeX..rangeX) {
                    val worldX = anchor.worldX + wx * pxX + wy * pyX
                    val worldZ = anchor.worldZ + wx * pxZ + wy * pyZ
                    if (abs(worldX - centerX) > viewRadius || abs(worldZ - centerZ) > viewRadius) continue

                    projVecIn[0] = worldX
                    projVecIn[1] = anchor.worldY
                    projVecIn[2] = worldZ
                    projVecIn[3] = 1f
                    Matrix.multiplyMV(projVecOut, 0, drawVpMatrix, 0, projVecIn, 0)
                    val cw = projVecOut[3]
                    if (cw <= 0.1f) continue
                    val ndcX = projVecOut[0] / cw
                    val ndcY = projVecOut[1] / cw
                    val ndcZ = projVecOut[2] / cw
                    if (ndcZ < -1f || ndcZ > 1f) continue
                    if (ndcX < -1.25f || ndcX > 1.25f || ndcY < -1.25f || ndcY > 1.25f) continue

                    val sx = (ndcX * 0.5f + 0.5f) * vw
                    val sy = (0.5f - ndcY * 0.5f) * vh
                    val dist2 = (sx - halfW) * (sx - halfW) + (sy - halfH) * (sy - halfH)
                    val existing = bestByCity[anchor.cityId]
                    if (existing == null || dist2 < existing.second) {
                        bestByCity[anchor.cityId] = ProjectedCityBillboard(
                            cityId = anchor.cityId,
                            tileX = anchor.tileX,
                            tileY = anchor.tileY,
                            screenX = sx,
                            screenY = sy,
                            scale = scale
                        ) to dist2
                    }
                }
            }
        }

        val nextList = bestByCity.values
            .map { it.first }
            .sortedBy { it.cityId }

        if (!billboardsDirty && billboardsNearlyEqual(lastEmittedBillboards, nextList)) {
            return
        }
        billboardsDirty = false
        lastEmittedBillboards = nextList
        cb(nextList)
    }

    private fun billboardsNearlyEqual(
        a: List<ProjectedCityBillboard>,
        b: List<ProjectedCityBillboard>
    ): Boolean {
        if (a.size != b.size) return false
        for (i in 0 until a.size) {
            val pa = a[i]
            val pb = b[i]
            if (pa.cityId != pb.cityId) return false
            if (abs(pa.screenX - pb.screenX) > 0.75f) return false
            if (abs(pa.screenY - pb.screenY) > 0.75f) return false
            if (abs(pa.scale - pb.scale) > 0.02f) return false
        }
        return true
    }

    private fun drawGpuMesh(mesh: GpuMesh) {
        if (mesh.indexCount <= 0 || mesh.vboId == 0 || mesh.iboId == 0) return

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.vboId)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, mesh.iboId)

        val stride = 10 * 4
        GLES20.glEnableVertexAttribArray(0)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, stride, 0)

        GLES20.glEnableVertexAttribArray(1)
        GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)

        GLES20.glEnableVertexAttribArray(2)
        GLES20.glVertexAttribPointer(2, 4, GLES20.GL_FLOAT, false, stride, 6 * 4)

        GLES20.glDrawElements(GLES20.GL_TRIANGLES, mesh.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
    }

    private fun clearMeshRefsOnContextCreated() {
        unitGpuCache.clear()
        worldSectors.clear()
        sectorCacheTopologyKey = Long.MIN_VALUE
        unitDrawItems = emptyList()
        selectedBorderBasePos = null
        cityWorldAnchors = emptyList()
        billboardsDirty = true
        pedestalMeshes = emptyList()
        selectionMeshes = emptyList()
        waterwheelMeshes = emptyList()
        heliRotorMeshes = emptyList()
        codexSolidMeshes = emptyList()
        codexWaterMeshes = emptyList()
        codexAnimEntries.clear()
    }

    private fun releaseWorldSectors() {
        worldSectors.values.forEach { it.release() }
        worldSectors.clear()
        sectorCacheTopologyKey = Long.MIN_VALUE
    }

    private fun releaseCodexMeshes() {
        codexSolidMeshes.forEach { it.release() }
        codexSolidMeshes = emptyList()
        codexWaterMeshes.forEach { it.release() }
        codexWaterMeshes = emptyList()
        // codexAnimEntries only hold shared references to waterwheelMeshes / heliRotorMeshes; never release them here.
        codexAnimEntries.clear()
    }

    private fun toGpuChunks(data: VoxelMeshData?): List<GpuMesh> {
        if (data == null || data.vertexCount <= 0) return emptyList()
        val builder = ChunkedGpuMeshBuilder()
        builder.appendShifted(data)
        return builder.build()
    }

    private fun ensureSharedStaticMeshes() {
        if (shroudCpuData == null) {
            val vb = VoxelBuilder()
            vb.addBox(0f, -0.35f, 0f, 10f, 0.7f, 10f, 0x2a2420)
            vb.addBox(0f, 0.08f, 0f, 9.6f, 0.16f, 9.6f, 0x3b332d)
            shroudCpuData = vb.solid.toMeshData()
        }
        if (borderCpuData == null) {
            val vb = VoxelBuilder()
            vb.addBox(0f, 0.34f, -4.75f, 9.5f, 0.08f, 0.30f, 0xFFFFFF)
            vb.addBox(0f, 0.34f, 4.75f, 9.5f, 0.08f, 0.30f, 0xFFFFFF)
            vb.addBox(-4.75f, 0.34f, 0f, 0.30f, 0.08f, 9.5f, 0xFFFFFF)
            vb.addBox(4.75f, 0.34f, 0f, 0.30f, 0.08f, 9.5f, 0xFFFFFF)
            borderCpuData = vb.solid.toMeshData()
        }
        if (pedestalMeshes.isEmpty()) {
            val vb = VoxelBuilder()
            vb.addBox(0f, 0.03f, 0f, 1.35f, 0.06f, 1.35f, 0xFFFFFF)
            pedestalMeshes = toGpuChunks(vb.solid.toMeshData())
        }
        if (selectionMeshes.isEmpty()) {
            val selVb = VoxelBuilder()
            selVb.addBox(0f, 0.48f, -4.85f, 10.0f, 0.22f, 0.34f, 0xE5BA4A)
            selVb.addBox(0f, 0.48f, 4.85f, 10.0f, 0.22f, 0.34f, 0xE5BA4A)
            selVb.addBox(-4.85f, 0.48f, 0f, 0.34f, 0.22f, 10.0f, 0xE5BA4A)
            selVb.addBox(4.85f, 0.48f, 0f, 0.34f, 0.22f, 10.0f, 0xE5BA4A)
            selectionMeshes = toGpuChunks(selVb.solid.toMeshData())
        }
        if (waterwheelMeshes.isEmpty()) {
            val wvb = VoxelBuilder()
            VoxelTerrainBuilders.buildWaterwheelOnly(wvb)
            waterwheelMeshes = toGpuChunks(wvb.solid.toMeshData())
        }
        if (heliRotorMeshes.isEmpty()) {
            val rvb = VoxelBuilder()
            VoxelUnitBuilders.buildHeliRotor(rvb)
            heliRotorMeshes = toGpuChunks(rvb.solid.toMeshData())
        }
    }

    private fun getOrCreateTileCpuData(key: TileProtoKey): CachedCpuPair {
        tileCpuCache[key]?.let { return it }
        if (tileCpuCache.size > 900) {
            tileCpuCache.clear()
        }
        val nb = if (key.matchStyle != MatchStyle.NONE &&
            (key.n != null || key.e != null || key.s != null || key.w != null)
        ) {
            NeighborSet(n = key.n, e = key.e, s = key.s, w = key.w)
        } else null

        val vb = VoxelBuilder(trackGround = true)
        VoxelTerrainBuilders.buildTileInto(vb, key.tileId, nb, key.matchStyle, key.blendRadius, true)
        val peakY = max(vb.solid.maxVertexY(0.3f), vb.water.maxVertexY(0.3f))
        val pair = CachedCpuPair(
            solid = vb.solid.toMeshData(),
            water = vb.water.toMeshData(),
            groundHeights = vb.groundHeights,
            peakY = peakY
        )
        tileCpuCache[key] = pair
        return pair
    }

    private fun getOrCreateExtraCpuData(key: ExtraProtoKey): CachedCpuPair {
        extraCpuCache[key]?.let { return it }
        val tileIdForY = when (key.baseYLevel) {
            0 -> VoxelTileId.OCEAN
            1 -> VoxelTileId.HILLS
            else -> VoxelTileId.MEADOW
        }
        val vb = VoxelBuilder()
        VoxelImprovementsBuilder.buildImprovementsInto(vb, setOf(key.extraId), tileIdForY)
        val pair = CachedCpuPair(vb.solid.toMeshData(), vb.water.toMeshData())
        extraCpuCache[key] = pair
        return pair
    }

    private fun getOrCreateCityCpuData(key: CityProtoKey): CachedCpuPair {
        cityCpuCache[key]?.let { return it }
        if (cityCpuCache.size > 240) {
            cityCpuCache.clear()
        }
        val tilePair = getOrCreateTileCpuData(key.tileKey)
        val vb = VoxelBuilder()
        val plazaY = VoxelCityBuilders.buildCityInto(
            vb = vb,
            tileId = key.tileKey.tileId,
            citySize = key.citySize,
            improvements = key.improvements,
            ownerColorHex = key.ownerColorHex,
            groundHeights = tilePair.groundHeights
        )
        val peakY = max(
            plazaY + 1.25f,
            max(vb.solid.maxVertexY(plazaY + 1.25f), vb.water.maxVertexY(plazaY))
        )
        val pair = CachedCpuPair(
            solid = vb.solid.toMeshData(),
            water = vb.water.toMeshData(),
            groundHeights = tilePair.groundHeights,
            plazaY = plazaY,
            peakY = peakY
        )
        cityCpuCache[key] = pair
        return pair
    }

    private fun getOrCreateUnitGpuMeshes(key: UnitProtoKey): List<GpuMesh> {
        unitGpuCache[key]?.let { return it }
        val uvb = VoxelBuilder()
        VoxelUnitBuilders.buildUnitInto(uvb, key.unitId, key.ownerColorHex)
        val meshes = toGpuChunks(uvb.solid.toMeshData())
        unitGpuCache[key] = meshes
        return meshes
    }

    private fun prepareSceneForSnapshot(snap: VoxelSceneSnapshot) {
        ensureSharedStaticMeshes()
        if (snap.mode != SceneRenderMode.WORLD_MAP) {
            releaseWorldSectors()
            unitDrawItems = emptyList()
            selectedBorderBasePos = null
            cityWorldAnchors = emptyList()
            billboardsDirty = true
            buildCodexMeshes(snap)
            return
        }
        releaseCodexMeshes()

        val w = max(1, snap.mapWidth)
        val h = max(1, snap.mapHeight)
        val spacing = currentSpacing(snap)
        val topoKey = (w.toLong() shl 40) xor (h.toLong() shl 24) xor
            (snap.topologyId.toLong() shl 16) xor (snap.wrapId.toLong() shl 12) xor
            (snap.matchStyle.ordinal.toLong() shl 8) xor (snap.blendRadius.toLong() shl 4) xor
            (if (snap.blendNeighbors) 1L else 0L)

        if (topoKey != sectorCacheTopologyKey) {
            releaseWorldSectors()
            sectorCacheTopologyKey = topoKey
        }

        val tileByCoord = HashMap<Int, RenderTileSpec>(snap.tiles.size)
        for (t in snap.tiles) {
            if (t.x in 0 until w && t.y in 0 until h) {
                tileByCoord[t.y * w + t.x] = t
            }
        }
        val bounds = MapTopology.mapGridBounds(w, h, snap.topologyId)
        val nbEnabled = snap.blendNeighbors && snap.matchStyle != MatchStyle.NONE

        fun knownAtMap(nmx: Int, nmy: Int): VoxelTileId? {
            val nat = MapTopology.mapToNative(nmx, nmy, w, h, snap.topologyId, snap.wrapId) ?: return null
            val nSpec = tileByCoord[nat.second * w + nat.first] ?: return null
            return if (nSpec.visibility == TileVisibility.UNEXPLORED) null else nSpec.tileId
        }

        val sectorCols = (w + SECTOR_SIZE - 1) / SECTOR_SIZE
        val sectorRows = (h + SECTOR_SIZE - 1) / SECTOR_SIZE
        val activeSectorKeys = HashSet<Long>(sectorCols * sectorRows)

        for (sy in 0 until sectorRows) {
            for (sx in 0 until sectorCols) {
                val secKey = (sy.toLong() shl 16) or sx.toLong()
                activeSectorKeys.add(secKey)

                val x0 = sx * SECTOR_SIZE
                val x1 = min(w, x0 + SECTOR_SIZE)
                val y0 = sy * SECTOR_SIZE
                val y1 = min(h, y0 + SECTOR_SIZE)

                // Compute sector content signature including visible neighbors for blending
                var sig = 1469598103934665603L
                for (gy in y0 until y1) {
                    for (gx in x0 until x1) {
                        val spec = tileByCoord[gy * w + gx]
                        sig = (sig * 1099511628211L) xor ((spec?.visibility?.ordinal ?: 0).toLong() + 1L)
                        if (spec != null && spec.visibility != TileVisibility.UNEXPLORED) {
                            sig = (sig * 1099511628211L) xor (spec.tileId.ordinal.toLong() + 31L)
                            sig = (sig * 1099511628211L) xor (spec.ownerColorHex?.toLong() ?: -1L)
                            for (ex in spec.extras) {
                                sig = (sig * 1099511628211L) xor (ex.ordinal.toLong() + 97L)
                            }
                            if (spec.hasCity) {
                                sig = (sig * 1099511628211L) xor 0x51A7L
                                sig = (sig * 1099511628211L) xor spec.citySize.toLong()
                                sig = (sig * 1099511628211L) xor (spec.cityOwnerColorHex?.toLong() ?: -13L)
                                for (impr in spec.cityImprovements) {
                                    sig = (sig * 1099511628211L) xor impr.hashCode().toLong()
                                }
                            }
                            if (nbEnabled) {
                                val (mx, my) = MapTopology.nativeToMap(gx, gy, w, snap.topologyId)
                                sig = (sig * 1099511628211L) xor (knownAtMap(mx, my - 1)?.ordinal?.toLong() ?: -3L)
                                sig = (sig * 1099511628211L) xor (knownAtMap(mx + 1, my)?.ordinal?.toLong() ?: -5L)
                                sig = (sig * 1099511628211L) xor (knownAtMap(mx, my + 1)?.ordinal?.toLong() ?: -7L)
                                sig = (sig * 1099511628211L) xor (knownAtMap(mx - 1, my)?.ordinal?.toLong() ?: -11L)
                            }
                        }
                    }
                }

                val existing = worldSectors[secKey]
                if (existing != null && existing.signature == sig) {
                    continue
                }
                existing?.release()

                val solidBuilder = ChunkedGpuMeshBuilder()
                val waterBuilder = ChunkedGpuMeshBuilder()
                val waterwheels = ArrayList<Pair<Float, Float>>(2)

                var minX = Float.MAX_VALUE
                var maxX = -Float.MAX_VALUE
                var minZ = Float.MAX_VALUE
                var maxZ = -Float.MAX_VALUE

                for (gy in y0 until y1) {
                    for (gx in x0 until x1) {
                        val spec = tileByCoord[gy * w + gx]
                        val (mx, my) = MapTopology.nativeToMap(gx, gy, w, snap.topologyId)
                        val ox = (mx - bounds.centerX) * spacing
                        val oz = (my - bounds.centerZ) * spacing
                        if (ox < minX) minX = ox
                        if (ox > maxX) maxX = ox
                        if (oz < minZ) minZ = oz
                        if (oz > maxZ) maxZ = oz

                        if (spec == null || spec.visibility == TileVisibility.UNEXPLORED) {
                            shroudCpuData?.let { solidBuilder.appendShifted(it, ox, 0f, oz) }
                            continue
                        }

                        // sRGB equivalent of 0.36 linear fog darkening
                        val fogMul = if (spec.visibility == TileVisibility.FOGGED) 0.629f else 1.0f
                        val key = TileProtoKey(
                            tileId = spec.tileId,
                            n = if (nbEnabled) knownAtMap(mx, my - 1) else null,
                            e = if (nbEnabled) knownAtMap(mx + 1, my) else null,
                            s = if (nbEnabled) knownAtMap(mx, my + 1) else null,
                            w = if (nbEnabled) knownAtMap(mx - 1, my) else null,
                            matchStyle = if (nbEnabled) snap.matchStyle else MatchStyle.NONE,
                            blendRadius = snap.blendRadius
                        )
                        val pair = getOrCreateTileCpuData(key)
                        pair.solid?.let { solidBuilder.appendShifted(it, ox, 0f, oz, fogMul, fogMul, fogMul) }
                        pair.water?.let { waterBuilder.appendShifted(it, ox, 0f, oz, fogMul, fogMul, fogMul) }

                        val yLevel = when (spec.tileId) {
                            VoxelTileId.OCEAN -> 0
                            VoxelTileId.HILLS, VoxelTileId.MOUNTAINS -> 1
                            else -> 2
                        }
                        for (ex in spec.extras) {
                            val exPair = getOrCreateExtraCpuData(ExtraProtoKey(ex, yLevel))
                            exPair.solid?.let { solidBuilder.appendShifted(it, ox, 0f, oz, fogMul, fogMul, fogMul) }
                            exPair.water?.let { waterBuilder.appendShifted(it, ox, 0f, oz, fogMul, fogMul, fogMul) }
                        }

                        if (spec.hasCity) {
                            val cityPair = getOrCreateCityCpuData(
                                CityProtoKey(
                                    tileKey = key,
                                    citySize = spec.citySize,
                                    improvements = spec.cityImprovements,
                                    ownerColorHex = spec.cityOwnerColorHex ?: spec.ownerColorHex
                                )
                            )
                            cityPair.solid?.let { solidBuilder.appendShifted(it, ox, 0f, oz, fogMul, fogMul, fogMul) }
                            cityPair.water?.let { waterBuilder.appendShifted(it, ox, 0f, oz, fogMul, fogMul, fogMul) }
                        }

                        spec.ownerColorHex?.let { rgb ->
                            borderCpuData?.let { bd ->
                                val cr = (((rgb shr 16) and 0xFF) / 255f) * fogMul
                                val cg = (((rgb shr 8) and 0xFF) / 255f) * fogMul
                                val cb = ((rgb and 0xFF) / 255f) * fogMul
                                val elev = if (yLevel == 1) 0.28f else 0f
                                solidBuilder.appendShifted(bd, ox, elev, oz, cr, cg, cb)
                            }
                        }

                        if (spec.tileId == VoxelTileId.WATERMILL && spec.visibility == TileVisibility.VISIBLE) {
                            waterwheels.add((ox - 2.45f) to (oz - 1.6f))
                        }
                    }
                }

                val cx = (minX + maxX) * 0.5f
                val cz = (minZ + maxZ) * 0.5f
                val rad = hypot(((maxX - minX) * 0.5f + 6f).toDouble(), ((maxZ - minZ) * 0.5f + 6f).toDouble()).toFloat()
                val sMeshes = solidBuilder.build()
                val wMeshes = waterBuilder.build()
                val triCount = sMeshes.sumOf { it.triangleCount } + wMeshes.sumOf { it.triangleCount }

                worldSectors[secKey] = WorldSector(
                    sx = sx, sy = sy, signature = sig,
                    centerX = cx, centerZ = cz, radius = rad,
                    solidMeshes = sMeshes, waterMeshes = wMeshes,
                    waterwheelPositions = waterwheels, triangleCount = triCount
                )
            }
        }

        // Remove any stale sectors if dimensions shrank
        val iter = worldSectors.entries.iterator()
        while (iter.hasNext()) {
            val e = iter.next()
            if (e.key !in activeSectorKeys) {
                e.value.release()
                iter.remove()
            }
        }

        fun tileKeyForSpec(spec: RenderTileSpec): TileProtoKey {
            val (mx, my) = MapTopology.nativeToMap(spec.x, spec.y, w, snap.topologyId)
            return TileProtoKey(
                tileId = spec.tileId,
                n = if (nbEnabled) knownAtMap(mx, my - 1) else null,
                e = if (nbEnabled) knownAtMap(mx + 1, my) else null,
                s = if (nbEnabled) knownAtMap(mx, my + 1) else null,
                w = if (nbEnabled) knownAtMap(mx - 1, my) else null,
                matchStyle = if (nbEnabled) snap.matchStyle else MatchStyle.NONE,
                blendRadius = snap.blendRadius
            )
        }

        // Build city billboard world anchors using exact cached city peak heights
        val anchors = ArrayList<CityWorldAnchor>(16)
        for (spec in snap.tiles) {
            if (!spec.hasCity || spec.cityId == null || spec.visibility == TileVisibility.UNEXPLORED) continue
            val (mx, my) = MapTopology.nativeToMap(spec.x, spec.y, w, snap.topologyId)
            val ox = (mx - bounds.centerX) * spacing
            val oz = (my - bounds.centerZ) * spacing
            val tKey = tileKeyForSpec(spec)
            val cityPair = getOrCreateCityCpuData(
                CityProtoKey(
                    tileKey = tKey,
                    citySize = spec.citySize,
                    improvements = spec.cityImprovements,
                    ownerColorHex = spec.cityOwnerColorHex ?: spec.ownerColorHex
                )
            )
            val anchorY = max(cityPair.plazaY + 1.55f, cityPair.peakY + 0.42f)
            anchors.add(CityWorldAnchor(spec.cityId, spec.x, spec.y, ox, anchorY, oz))
        }
        cityWorldAnchors = anchors
        billboardsDirty = true

        // Build unit list & selected tile highlight (never triggers sector rebuilds!)
        unitDrawItems = emptyList()
        if (unitGpuCache.size > 160) {
            unitGpuCache.values.forEach { list -> list.forEach { it.release() } }
            unitGpuCache.clear()
        }
        val unitsList = ArrayList<UnitDrawItem>(snap.units.size)
        val unitsByTile = snap.units.groupBy { it.y * w + it.x }
        for ((idx, tileUnits) in unitsByTile) {
            val tSpec = tileByCoord[idx] ?: continue
            if (tSpec.visibility != TileVisibility.VISIBLE) continue
            val gx = idx % w
            val gy = idx / w
            val (mx, my) = MapTopology.nativeToMap(gx, gy, w, snap.topologyId)
            val ox = (mx - bounds.centerX) * spacing
            val oz = (my - bounds.centerZ) * spacing
            val fallbackBaseY = when (tSpec.tileId) {
                VoxelTileId.OCEAN -> 0.18f
                VoxelTileId.COAST, VoxelTileId.LAKE -> 0.20f
                VoxelTileId.HILLS, VoxelTileId.MOUNTAINS -> 0.65f
                else -> 0.28f
            }
            val tilePair = getOrCreateTileCpuData(tileKeyForSpec(tSpec))
            val cityPlazaY = if (tSpec.hasCity) {
                getOrCreateCityCpuData(
                    CityProtoKey(
                        tileKey = tileKeyForSpec(tSpec),
                        citySize = tSpec.citySize,
                        improvements = tSpec.cityImprovements,
                        ownerColorHex = tSpec.cityOwnerColorHex ?: tSpec.ownerColorHex
                    )
                ).plazaY
            } else Float.NEGATIVE_INFINITY

            tileUnits.forEachIndexed { uIdx, uSpec ->
                val angle = (uIdx.toFloat() / max(1, tileUnits.size)) * PI.toFloat() * 2f
                val rad = if (tileUnits.size == 1) 0f else 2.15f
                val lx = cos(angle) * rad
                val lz = sin(angle) * rad
                val px = ox + lx
                val pz = oz + lz
                val (_, localMaxY) = VoxelTerrainBuilders.surfaceHeightRange(
                    tilePair.groundHeights, lx, lz, 1.15f, 1.15f, fallbackBaseY
                )
                val landBaseY = max(
                    localMaxY + 0.02f,
                    if (tSpec.hasCity && rad < 1.35f) cityPlazaY + 0.02f else Float.NEGATIVE_INFINITY
                )
                val py = when (uSpec.unitId.domain) {
                    UnitDomain.AIR -> landBaseY + 1.85f
                    UnitDomain.SEA -> 0.14f
                    UnitDomain.LAND -> landBaseY
                }
                val scale = if (uSpec.isSelected) 1.55f else 1.35f
                val meshes = getOrCreateUnitGpuMeshes(UnitProtoKey(uSpec.unitId, uSpec.ownerColorHex))
                val pedRgb = if (uSpec.isSelected) 0xE5BA4A else uSpec.ownerColorHex
                unitsList.add(
                    UnitDrawItem(
                        meshes = meshes,
                        x = px, y = py, z = pz, scale = scale,
                        pedR = srgbByteToLinear(((pedRgb shr 16) and 0xFF) / 255f),
                        pedG = srgbByteToLinear(((pedRgb shr 8) and 0xFF) / 255f),
                        pedB = srgbByteToLinear((pedRgb and 0xFF) / 255f),
                        hasRotor = uSpec.unitId == VoxelUnitId.HELICOPTER
                    )
                )
            }
        }
        unitDrawItems = unitsList

        val sx = snap.selectedTileX
        val sy = snap.selectedTileY
        selectedBorderBasePos = if (sx != null && sy != null && sx in 0 until w && sy in 0 until h) {
            val (mx, my) = MapTopology.nativeToMap(sx, sy, w, snap.topologyId)
            val ox = (mx - bounds.centerX) * spacing
            val oz = (my - bounds.centerZ) * spacing
            val selTile = tileByCoord[sy * w + sx]
            val selY = if (selTile != null && (selTile.tileId == VoxelTileId.HILLS || selTile.tileId == VoxelTileId.MOUNTAINS)) 0.28f else 0f
            Triple(ox, selY, oz)
        } else null
    }

    private fun buildCodexMeshes(snap: VoxelSceneSnapshot) {
        releaseCodexMeshes()
        val solidBuilder = ChunkedGpuMeshBuilder()
        val waterBuilder = ChunkedGpuMeshBuilder()

        fun appendBuilder(vb: VoxelBuilder) {
            vb.solid.toMeshData()?.let { solidBuilder.appendShifted(it) }
            vb.water.toMeshData()?.let { waterBuilder.appendShifted(it) }
        }

        when (snap.mode) {
            SceneRenderMode.CODEX_SINGLE -> {
                val nb = if (snap.matchStyle != MatchStyle.NONE) snap.codexSingleNeighbors else null
                val vb = VoxelBuilder()
                VoxelTerrainBuilders.buildTileInto(vb, snap.codexSingleTile, nb, snap.matchStyle, snap.blendRadius, true)
                VoxelImprovementsBuilder.buildImprovementsInto(vb, snap.codexExtras, snap.codexSingleTile)
                appendBuilder(vb)
                if (snap.codexSingleTile == VoxelTileId.WATERMILL && waterwheelMeshes.isNotEmpty()) {
                    codexAnimEntries.add(CodexAnimEntry(waterwheelMeshes, -2.45f, 0.65f, -1.6f, 1f, 0))
                }
                if (snap.codexUnits.isNotEmpty()) {
                    val baseY = when (snap.codexSingleTile) {
                        VoxelTileId.OCEAN -> 0.18f
                        VoxelTileId.COAST, VoxelTileId.LAKE -> 0.20f
                        VoxelTileId.HILLS, VoxelTileId.MOUNTAINS -> 0.65f
                        else -> 0.28f
                    }
                    snap.codexUnits.forEachIndexed { idx, uid ->
                        val angle = (idx.toFloat() / max(1, snap.codexUnits.size)) * PI.toFloat() * 2f
                        val rad = if (snap.codexUnits.size == 1) 0f else 2.1f
                        val px = cos(angle) * rad
                        val pz = sin(angle) * rad
                        val py = when (uid.domain) {
                            UnitDomain.AIR -> baseY + 1.85f
                            UnitDomain.SEA -> 0.14f
                            UnitDomain.LAND -> baseY
                        }
                        val uvb = VoxelBuilder(px, py, pz, 1.15f)
                        VoxelUnitBuilders.buildUnitInto(uvb, uid)
                        appendBuilder(uvb)
                        if (uid == VoxelUnitId.HELICOPTER && heliRotorMeshes.isNotEmpty()) {
                            codexAnimEntries.add(CodexAnimEntry(heliRotorMeshes, px, py + 0.54f * 1.15f, pz + 0.10f * 1.15f, 1.15f, 1))
                        }
                    }
                }
            }

            SceneRenderMode.CODEX_UNIT_SOLO -> {
                val ped = VoxelBuilder()
                VoxelTerrainBuilders.addStandardPlinth(ped, "soil")
                ped.addBox(0f, 0.12f, 0f, 10f, 0.24f, 10f, 0xcbd5e1)
                appendBuilder(ped)
                val units = snap.codexUnits.ifEmpty { listOf(VoxelUnitId.LEGION) }
                units.forEachIndexed { idx, uid ->
                    val angle = (idx.toFloat() / max(1, units.size)) * PI.toFloat() * 2f
                    val rad = if (units.size == 1) 0f else 2.2f
                    val px = cos(angle) * rad
                    val pz = sin(angle) * rad
                    val uvb = VoxelBuilder(px, 0.25f, pz, 2.1f)
                    VoxelUnitBuilders.buildUnitInto(uvb, uid)
                    appendBuilder(uvb)
                    if (uid == VoxelUnitId.HELICOPTER && heliRotorMeshes.isNotEmpty()) {
                        codexAnimEntries.add(CodexAnimEntry(heliRotorMeshes, px, 0.25f + 0.54f * 2.1f, pz + 0.10f * 2.1f, 2.1f, 1))
                    }
                }
            }

            SceneRenderMode.CODEX_GRID_19 -> {
                val all = VoxelTileId.entries
                val cols = 5
                val spacing = if (snap.blendNeighbors) 10.0f else 12.0f
                all.forEachIndexed { idx, tid ->
                    val r = idx / cols
                    val c = idx % cols
                    val nb = if (snap.blendNeighbors && snap.matchStyle != MatchStyle.NONE) {
                        NeighborSet(
                            n = if (r > 0) all[idx - cols] else null,
                            s = if (idx + cols < all.size) all[idx + cols] else null,
                            w = if (c > 0) all[idx - 1] else null,
                            e = if (c + 1 < cols && idx + 1 < all.size) all[idx + 1] else null
                        )
                    } else null
                    val ox = (c - 2f) * spacing
                    val oz = (r - 1.5f) * spacing
                    val vb = VoxelBuilder(ox, 0f, oz)
                    VoxelTerrainBuilders.buildTileInto(vb, tid, nb, snap.matchStyle, snap.blendRadius, true)
                    appendBuilder(vb)
                    if (tid == VoxelTileId.WATERMILL && waterwheelMeshes.isNotEmpty()) {
                        codexAnimEntries.add(CodexAnimEntry(waterwheelMeshes, ox - 2.45f, 0.65f, oz - 1.6f, 1f, 0))
                    }
                }
                if (snap.blendNeighbors && snap.matchStyle != MatchStyle.NONE) {
                    val svb = VoxelBuilder()
                    VoxelTerrainBuilders.buildNeighborBlendSeams(svb, all, cols, spacing)
                    appendBuilder(svb)
                }
            }

            SceneRenderMode.CODEX_RANDOM_MAP -> {
                val mapTiles = if (snap.tiles.size == 36) snap.tiles.map { it.tileId } else generateShowcase6x6()
                val cols = 6
                val spacing = if (snap.blendNeighbors) 10.0f else 11.8f
                mapTiles.forEachIndexed { idx, tid ->
                    val r = idx / cols
                    val c = idx % cols
                    val nb = if (snap.blendNeighbors && snap.matchStyle != MatchStyle.NONE) {
                        NeighborSet(
                            n = if (r > 0) mapTiles[idx - cols] else null,
                            s = if (idx + cols < mapTiles.size) mapTiles[idx + cols] else null,
                            w = if (c > 0) mapTiles[idx - 1] else null,
                            e = if (c + 1 < cols && idx + 1 < mapTiles.size) mapTiles[idx + 1] else null
                        )
                    } else null
                    val ox = (c - 2.5f) * spacing
                    val oz = (r - 2.5f) * spacing
                    val vb = VoxelBuilder(ox, 0f, oz)
                    VoxelTerrainBuilders.buildTileInto(vb, tid, nb, snap.matchStyle, snap.blendRadius, true)
                    appendBuilder(vb)
                    if (tid == VoxelTileId.WATERMILL && waterwheelMeshes.isNotEmpty()) {
                        codexAnimEntries.add(CodexAnimEntry(waterwheelMeshes, ox - 2.45f, 0.65f, oz - 1.6f, 1f, 0))
                    }
                }
                if (snap.blendNeighbors && snap.matchStyle != MatchStyle.NONE) {
                    val svb = VoxelBuilder()
                    VoxelTerrainBuilders.buildNeighborBlendSeams(svb, mapTiles, cols, spacing)
                    appendBuilder(svb)
                }
            }

            SceneRenderMode.WORLD_MAP -> Unit
        }

        codexSolidMeshes = solidBuilder.build()
        codexWaterMeshes = waterBuilder.build()
    }

    private fun srgbByteToLinear(c: Float): Float = max(0.0001f, c).pow(2.2f)

    companion object {
        private const val SECTOR_SIZE = 4

        fun generateShowcase6x6(seed: Int = 4242): List<VoxelTileId> {
            val rng = DeterministicRng(seed)
            val p1 = rng.nextFloat() * 10f
            val p2 = rng.nextFloat() * 10f
            val size = 6
            val grid = MutableList(size * size) { VoxelTileId.OCEAN }
            for (r in 0 until size) {
                for (c in 0 until size) {
                    val nx = (c - (size - 1) / 2f) / (size / 2f)
                    val nz = (r - (size - 1) / 2f) / (size / 2f)
                    val edgeDist = sqrt(nx * nx + nz * nz)
                    val elev = sin(c * 0.9f + p1) * cos(r * 0.85f + p2) * 0.45f + (1.0f - edgeDist * 0.85f) + (rng.nextFloat() - 0.5f) * 0.22f
                    val moist = cos(c * 0.7f - p2) * sin(r * 0.75f + p1) * 0.5f + 0.5f
                    val lat = abs(r - (size - 1) / 2f) / ((size - 1) / 2f)
                    val id = if (elev > 0.24f) {
                        when {
                            elev > 0.95f -> VoxelTileId.MOUNTAINS
                            elev > 0.76f -> VoxelTileId.HILLS
                            lat > 0.86f -> if (elev > 0.58f) VoxelTileId.ICE else VoxelTileId.TUNDRA
                            moist > 0.72f -> if (lat < 0.35f) VoxelTileId.JUNGLE else if (rng.nextFloat() > 0.65f) VoxelTileId.SWAMP else VoxelTileId.FOREST
                            moist < 0.28f -> if (lat < 0.48f) VoxelTileId.DESERT else VoxelTileId.PLAINS
                            elev < 0.34f && moist > 0.62f -> VoxelTileId.LAKE
                            else -> {
                                val pick = rng.nextFloat()
                                when {
                                    pick > 0.88f -> VoxelTileId.MEDIEVAL
                                    pick > 0.80f -> VoxelTileId.ANCIENT
                                    pick > 0.73f -> VoxelTileId.WATERMILL
                                    pick > 0.66f -> VoxelTileId.HOMESTEAD
                                    pick > 0.42f -> VoxelTileId.FOREST
                                    pick > 0.20f -> VoxelTileId.MEADOW
                                    else -> VoxelTileId.PLAINS
                                }
                            }
                        }
                    } else VoxelTileId.OCEAN
                    grid[r * size + c] = id
                }
            }
            val finalGrid = grid.toMutableList()
            for (r in 0 until size) {
                for (c in 0 until size) {
                    val idx = r * size + c
                    if (grid[idx] != VoxelTileId.OCEAN) continue
                    val nbs = listOfNotNull(
                        if (r > 0) grid[(r - 1) * size + c] else null,
                        if (r + 1 < size) grid[(r + 1) * size + c] else null,
                        if (c > 0) grid[r * size + c - 1] else null,
                        if (c + 1 < size) grid[r * size + c + 1] else null
                    )
                    if (nbs.any { it.isLand }) {
                        finalGrid[idx] = VoxelTileId.COAST
                    }
                }
            }
            return finalGrid
        }

        private val VERTEX_SHADER = """
            attribute vec3 aPos;
            attribute vec3 aNormal;
            attribute vec4 aColor;

            uniform mat4 uVP;
            uniform vec4 uOffsetScale;
            uniform vec4 uTint;
            uniform vec3 uLocalRot;

            varying vec4 vColor;
            varying vec3 vNormal;
            varying vec3 vWorldPos;

            void main() {
                vec3 p = aPos * uOffsetScale.w;
                vec3 n = aNormal;
                if (uLocalRot.x != 0.0) {
                    float c = cos(uLocalRot.x);
                    float s = sin(uLocalRot.x);
                    p = vec3(p.x, p.y * c - p.z * s, p.y * s + p.z * c);
                    n = vec3(n.x, n.y * c - n.z * s, n.y * s + n.z * c);
                }
                if (uLocalRot.y != 0.0) {
                    float c = cos(uLocalRot.y);
                    float s = sin(uLocalRot.y);
                    p = vec3(p.x * c + p.z * s, p.y, -p.x * s + p.z * c);
                    n = vec3(n.x * c + n.z * s, n.y, -n.x * s + n.z * c);
                }
                vec3 world = p + uOffsetScale.xyz;
                gl_Position = uVP * vec4(world, 1.0);
                vWorldPos = world;
                vNormal = normalize(n);
                vec3 safeSrgb = clamp(aColor.rgb, vec3(0.0001), vec3(1.0));
                vColor = vec4(pow(safeSrgb, vec3(2.2)) * uTint.rgb, aColor.a * uTint.a);
            }
        """.trimIndent()

        private val FRAGMENT_SHADER = """
            #ifdef GL_FRAGMENT_PRECISION_HIGH
            precision highp float;
            #else
            precision mediump float;
            #endif

            varying vec4 vColor;
            varying vec3 vNormal;
            varying vec3 vWorldPos;

            vec3 acesToneMap(vec3 x) {
                float a = 2.51;
                float b = 0.03;
                float c = 2.43;
                float d = 0.59;
                float e = 0.14;
                return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
            }

            void main() {
                vec3 N = normalize(vNormal);

                float hemiFactor = N.y * 0.5 + 0.5;
                vec3 skyCol = vec3(0.86, 0.91, 1.00);
                vec3 gndCol = vec3(0.16, 0.11, 0.07);
                vec3 hemi = mix(gndCol, skyCol, hemiFactor) * 0.58;

                vec3 L1 = normalize(vec3(16.0, 26.0, 14.0));
                float ndl1 = max(dot(N, L1), 0.0);
                vec3 sun = vec3(1.0, 0.92, 0.78) * ndl1 * 1.12;

                vec3 L2 = normalize(vec3(-12.0, 8.0, -14.0));
                float ndl2 = max(dot(N, L2), 0.0);
                vec3 rim = vec3(0.46, 0.72, 1.00) * ndl2 * 0.26;

                float ao = clamp(0.88 + vWorldPos.y * 0.03, 0.78, 1.05);

                vec3 linearCol = vColor.rgb * (hemi + sun + rim) * ao;
                vec3 mapped = acesToneMap(linearCol * 0.98);
                vec3 srgb = pow(max(mapped, vec3(0.0001)), vec3(1.0 / 2.2));
                float dither = (mod(gl_FragCoord.x + gl_FragCoord.y * 2.0, 4.0) - 1.5) * (0.35 / 255.0);
                gl_FragColor = vec4(clamp(srgb + dither, 0.0, 1.0), vColor.a);
            }
        """.trimIndent()

        private fun compileShader(type: Int, src: String): Int {
            val id = GLES20.glCreateShader(type)
            GLES20.glShaderSource(id, src)
            GLES20.glCompileShader(id)
            val compiled = IntArray(1)
            GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                Log.e("FreecivGLRenderer", "Shader compile failed: ${GLES20.glGetShaderInfoLog(id)}")
            }
            return id
        }
    }
}
