package com.example.voxel

import kotlin.math.sin

object VoxelImprovementsBuilder {

    fun buildImprovementsInto(
        vb: VoxelBuilder,
        extras: Set<VoxelExtraId>,
        tileId: VoxelTileId
    ) {
        if (extras.isEmpty()) return
        val baseY = when (tileId) {
            VoxelTileId.OCEAN -> 0.16f
            VoxelTileId.HILLS, VoxelTileId.MOUNTAINS -> 0.55f
            else -> 0.28f
        }

        for (id in extras) {
            when (id) {
                VoxelExtraId.ROAD -> {
                    vb.addBox(0f, baseY + 0.02f, 0f, 10f, 0.05f, 0.85f, 0x9e9788)
                    vb.addBox(0f, baseY + 0.02f, 0f, 0.85f, 0.05f, 10f, 0x9e9788)
                    vb.addBox(0f, baseY + 0.03f, 0f, 1.05f, 0.04f, 1.05f, 0xb8b0a0)
                }
                VoxelExtraId.RAILROAD -> {
                    vb.addBox(0f, baseY + 0.05f, 0f, 10f, 0.04f, 0.65f, 0x5d4037)
                    vb.addBox(0f, baseY + 0.09f, -0.18f, 10f, 0.05f, 0.07f, 0xcfd8dc)
                    vb.addBox(0f, baseY + 0.09f, 0.18f, 10f, 0.05f, 0.07f, 0xcfd8dc)
                }
                VoxelExtraId.MAGLEV -> {
                    var x = -4.0f
                    while (x <= 4.0f) {
                        vb.addBox(x, baseY + 0.25f, 0f, 0.28f, 0.50f, 0.28f, 0x546e7a)
                        x += 2.0f
                    }
                    vb.addBox(0f, baseY + 0.55f, 0f, 10f, 0.14f, 0.56f, 0xeceff1)
                    vb.addBox(0f, baseY + 0.63f, 0f, 10f, 0.05f, 0.18f, 0x00e5ff)
                }
                VoxelExtraId.RIVER -> {
                    var i = -4.5f
                    while (i <= 4.5f) {
                        val zOff = sin(i * 0.55f) * 1.3f
                        vb.addBox(i, baseY + 0.01f, zOff, 0.55f, 0.08f, 0.95f, 0x1ca3ec, transparent = true, opacity = 0.82f)
                        vb.addBox(i, baseY + 0.04f, zOff - 0.52f, 0.35f, 0.10f, 0.18f, 0x78909c)
                        i += 0.5f
                    }
                }
                VoxelExtraId.CANAL -> {
                    vb.addBox(0f, baseY + 0.08f, -0.75f, 10f, 0.20f, 0.24f, 0x90a4ae)
                    vb.addBox(0f, baseY + 0.08f, 0.75f, 10f, 0.20f, 0.24f, 0x90a4ae)
                    vb.addBox(0f, baseY + 0.04f, 0.00f, 10f, 0.12f, 1.25f, 0x0288d1, transparent = true, opacity = 0.82f)
                }
                VoxelExtraId.BRIDGE -> {
                    vb.addBox(-0.9f, baseY + 0.20f, 0f, 0.30f, 0.40f, 1.1f, 0x78909c)
                    vb.addBox(0.9f, baseY + 0.20f, 0f, 0.30f, 0.40f, 1.1f, 0x78909c)
                    vb.addBox(0.0f, baseY + 0.42f, 0f, 2.4f, 0.14f, 1.1f, 0x8d6e63)
                    vb.addBox(0.0f, baseY + 0.56f, -0.5f, 2.4f, 0.14f, 0.10f, 0x5d4037)
                    vb.addBox(0.0f, baseY + 0.56f, 0.5f, 2.4f, 0.14f, 0.10f, 0x5d4037)
                }
                VoxelExtraId.IRRIGATION -> {
                    var x = -3.4f
                    while (x <= -1.0f) {
                        vb.addBox(x, baseY + 0.03f, 2.2f, 0.18f, 0.06f, 3.2f, 0x29b6f6, transparent = true, opacity = 0.8f)
                        vb.addBox(x + 0.4f, baseY + 0.06f, 2.2f, 0.36f, 0.10f, 3.0f, 0x66bb6a)
                        x += 0.8f
                    }
                }
                VoxelExtraId.FARMLAND -> {
                    var x = 1.2f
                    while (x <= 3.8f) {
                        var z = 1.2f
                        while (z <= 3.8f) {
                            vb.addBox(x, baseY + 0.16f, z, 0.26f, 0.30f, 0.26f, 0xe6c245)
                            z += 0.42f
                        }
                        x += 0.42f
                    }
                    VoxelTerrainBuilders.addPitchedBuilding(vb, 2.5f, baseY, -2.8f, 1.3f, 0.75f, 1.1f, 0xc5b097, 0xb73a32, 0x5d4037, false)
                }
                VoxelExtraId.MINE -> {
                    vb.addBox(-2.8f, baseY + 0.45f, -2.5f, 1.4f, 0.9f, 1.2f, 0x546e7a)
                    vb.addBox(-2.8f, baseY + 0.32f, -1.85f, 0.65f, 0.64f, 0.15f, 0x1e293b)
                    vb.addBox(-2.8f, baseY + 0.12f, -1.2f, 0.36f, 0.24f, 0.42f, 0x455a64)
                    vb.addBox(-1.6f, baseY + 0.22f, -2.4f, 0.65f, 0.44f, 0.65f, 0x37474f)
                }
                VoxelExtraId.OIL_WELL -> {
                    vb.addBox(2.2f, baseY + 0.40f, 2.2f, 0.28f, 0.80f, 0.28f, 0xd32f2f)
                    vb.addBox(2.2f, baseY + 0.86f, 2.2f, 1.10f, 0.16f, 0.22f, 0x212121)
                    vb.addBox(3.3f, baseY + 0.32f, 2.2f, 0.65f, 0.64f, 0.65f, 0xcfd8dc)
                }
                VoxelExtraId.OIL_PLATFORM -> {
                    val py = baseY + 0.55f
                    vb.addBox(-0.8f, py - 0.3f, -0.8f, 0.22f, 1.1f, 0.22f, 0xf57c00)
                    vb.addBox(0.8f, py - 0.3f, -0.8f, 0.22f, 1.1f, 0.22f, 0xf57c00)
                    vb.addBox(-0.8f, py - 0.3f, 0.8f, 0.22f, 1.1f, 0.22f, 0xf57c00)
                    vb.addBox(0.8f, py - 0.3f, 0.8f, 0.22f, 1.1f, 0.22f, 0xf57c00)
                    vb.addBox(0f, py + 0.25f, 0f, 2.2f, 0.18f, 2.2f, 0x546e7a)
                    vb.addBox(0f, py + 0.95f, 0f, 0.42f, 1.2f, 0.42f, 0xcfd8dc)
                    vb.addBox(-0.8f, py + 0.38f, 0.7f, 0.7f, 0.08f, 0.7f, 0xfdd835)
                }
                VoxelExtraId.FORT -> {
                    vb.addBox(0f, baseY + 0.28f, -0.8f, 1.8f, 0.56f, 0.16f, 0x795548)
                    vb.addBox(0f, baseY + 0.28f, 0.8f, 1.8f, 0.56f, 0.16f, 0x795548)
                    vb.addBox(-0.8f, baseY + 0.28f, 0f, 0.16f, 0.56f, 1.8f, 0x795548)
                    vb.addBox(0.8f, baseY + 0.28f, 0f, 0.16f, 0.56f, 1.8f, 0x795548)
                    vb.addBox(0.5f, baseY + 0.55f, -0.5f, 0.45f, 1.1f, 0.45f, 0x5d4037)
                }
                VoxelExtraId.FORTRESS -> {
                    vb.addBox(0f, baseY + 0.45f, 0f, 2.4f, 0.9f, 2.4f, 0x78909c)
                    arrayOf(-1.1f to -1.1f, 1.1f to -1.1f, -1.1f to 1.1f, 1.1f to 1.1f).forEach { (x, z) ->
                        vb.addBox(x, baseY + 0.65f, z, 0.55f, 1.3f, 0.55f, 0x607d8b)
                    }
                    vb.addBox(0f, baseY + 1.25f, 0f, 0.08f, 0.7f, 0.08f, 0x4e342e)
                    vb.addBox(0.22f, baseY + 1.45f, 0f, 0.38f, 0.24f, 0.05f, 0xd32f2f)
                }
                VoxelExtraId.CASTLE -> {
                    vb.addBox(0f, baseY + 0.85f, 0f, 2.0f, 1.7f, 1.8f, 0x8b9199)
                    vb.addBox(0f, baseY + 1.85f, 0f, 2.2f, 0.28f, 2.0f, 0x546e7a)
                    vb.addBox(-0.8f, baseY + 1.25f, 0.9f, 0.5f, 2.5f, 0.5f, 0x6e747c)
                    vb.addBox(0.8f, baseY + 1.25f, 0.9f, 0.5f, 2.5f, 0.5f, 0x6e747c)
                    vb.addBox(0f, baseY + 2.25f, 0f, 0.08f, 0.8f, 0.08f, 0x4e342e)
                    vb.addBox(0.25f, baseY + 2.45f, 0f, 0.45f, 0.28f, 0.06f, 0xfbc02d)
                }
                VoxelExtraId.BUNKER -> {
                    vb.addBox(-2.2f, baseY + 0.28f, 2.2f, 1.6f, 0.56f, 1.4f, 0x6b7280)
                    vb.addBox(-2.2f, baseY + 0.62f, 2.2f, 1.8f, 0.16f, 1.6f, 0x4b5563)
                    vb.addBox(-2.2f, baseY + 0.42f, 2.92f, 0.9f, 0.12f, 0.08f, 0x111827)
                }
                VoxelExtraId.AIRSTRIP -> {
                    vb.addBox(0f, baseY + 0.04f, -2.5f, 7.2f, 0.08f, 1.4f, 0x374151)
                    var x = -3.0f
                    while (x <= 3.0f) {
                        vb.addBox(x, baseY + 0.09f, -2.5f, 0.5f, 0.02f, 0.12f, 0xf9fafb)
                        x += 1.0f
                    }
                    vb.addBox(3.4f, baseY + 0.4f, -1.6f, 0.08f, 0.8f, 0.08f, 0x9ca3af)
                    vb.addBox(3.6f, baseY + 0.72f, -1.6f, 0.35f, 0.14f, 0.14f, 0xf97316)
                }
                VoxelExtraId.AIRBASE -> {
                    vb.addBox(0f, baseY + 0.04f, 2.6f, 7.0f, 0.08f, 1.4f, 0x374151)
                    vb.addBox(-2.4f, baseY + 0.42f, 1.2f, 1.6f, 0.84f, 1.2f, 0x9ca3af)
                    vb.addBox(-0.8f, baseY + 0.75f, 1.2f, 0.48f, 1.5f, 0.48f, 0xcbd5e1)
                    vb.addBox(-0.8f, baseY + 1.55f, 1.2f, 0.68f, 0.28f, 0.68f, 0x38bdf8)
                    vb.addBox(-0.8f, baseY + 1.85f, 1.2f, 0.42f, 0.20f, 0.08f, 0xf8fafc)
                }
                VoxelExtraId.BUOY -> {
                    vb.addBox(0f, baseY + 0.14f, 0f, 0.52f, 0.24f, 0.52f, 0xef4444)
                    vb.addBox(0f, baseY + 0.46f, 0f, 0.22f, 0.42f, 0.22f, 0xffffff)
                    vb.addBox(0f, baseY + 0.74f, 0f, 0.16f, 0.16f, 0.16f, 0xfbbf24)
                }
                VoxelExtraId.HIDEOUT -> {
                    vb.addBox(2.6f, baseY + 0.24f, -2.6f, 0.9f, 0.48f, 0.8f, 0x3f6212)
                    vb.addBox(2.6f, baseY + 0.52f, -2.6f, 1.0f, 0.14f, 0.9f, 0x365314)
                    vb.addBox(1.8f, baseY + 0.12f, -2.6f, 0.2f, 0.24f, 0.2f, 0xf97316)
                }
                VoxelExtraId.VILLAGE -> {
                    arrayOf(-2.2f to -1.8f, -1.2f to -2.6f, -2.8f to -2.9f).forEach { (vx, vz) ->
                        vb.addBox(vx, baseY + 0.24f, vz, 0.65f, 0.48f, 0.65f, 0xb89b72)
                        vb.addBox(vx, baseY + 0.58f, vz, 0.78f, 0.22f, 0.78f, 0xd4b45e)
                    }
                    vb.addBox(-2.0f, baseY + 0.50f, -2.2f, 0.14f, 1.0f, 0.14f, 0x5d4037)
                }
                VoxelExtraId.RUINS -> {
                    vb.addBox(2.0f, baseY + 0.45f, -2.2f, 0.24f, 0.90f, 0.24f, 0x9ca3af)
                    vb.addBox(2.8f, baseY + 0.30f, -2.2f, 0.24f, 0.60f, 0.24f, 0x9ca3af)
                    vb.addBox(2.4f, baseY + 0.18f, -1.5f, 0.95f, 0.24f, 0.24f, 0x6b7280)
                    vb.addBox(2.1f, baseY + 0.12f, -2.2f, 0.35f, 0.18f, 0.35f, 0x65a30d)
                }
                VoxelExtraId.POLLUTION -> {
                    vb.addBox(-1.8f, baseY + 0.04f, 1.8f, 1.6f, 0.08f, 1.4f, 0x4d7c0f)
                    vb.addBox(-1.2f, baseY + 0.22f, 2.1f, 0.55f, 0.44f, 0.55f, 0x374151)
                    vb.addBox(-1.2f, baseY + 0.58f, 2.1f, 0.22f, 0.55f, 0.22f, 0x1f2937)
                }
                VoxelExtraId.FALLOUT -> {
                    vb.addBox(1.8f, baseY + 0.06f, 1.8f, 1.4f, 0.12f, 1.4f, 0x84cc16)
                    vb.addBox(1.8f, baseY + 0.14f, 1.8f, 0.6f, 0.10f, 0.6f, 0xfde047)
                    vb.addBox(1.2f, baseY + 0.18f, 1.2f, 0.35f, 0.24f, 0.35f, 0xa3e635)
                }
            }
        }
    }
}
