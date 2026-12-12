package com.example.voxel

object VoxelUnitBuilders {

    private fun addVoxelSoldier(
        vb: VoxelBuilder,
        cx: Float, y: Float, cz: Float,
        bodyCol: Int,
        headCol: Int = 0xf1c27d,
        legCol: Int = 0x37474f,
        helmCol: Int? = null,
        scale: Float = 1.0f
    ) {
        vb.addBox(cx - 0.08f * scale, y + 0.16f * scale, cz, 0.11f * scale, 0.32f * scale, 0.12f * scale, legCol)
        vb.addBox(cx + 0.08f * scale, y + 0.16f * scale, cz, 0.11f * scale, 0.32f * scale, 0.12f * scale, legCol)
        vb.addBox(cx, y + 0.48f * scale, cz, 0.30f * scale, 0.36f * scale, 0.18f * scale, bodyCol)
        vb.addBox(cx - 0.20f * scale, y + 0.48f * scale, cz, 0.10f * scale, 0.30f * scale, 0.12f * scale, bodyCol)
        vb.addBox(cx + 0.20f * scale, y + 0.48f * scale, cz, 0.10f * scale, 0.30f * scale, 0.12f * scale, bodyCol)
        vb.addBox(cx, y + 0.78f * scale, cz, 0.22f * scale, 0.22f * scale, 0.22f * scale, headCol)
        if (helmCol != null) {
            vb.addBox(cx, y + 0.89f * scale, cz, 0.26f * scale, 0.12f * scale, 0.26f * scale, helmCol)
        }
    }

    private fun addVoxelHorse(vb: VoxelBuilder, cx: Float, y: Float, cz: Float, coatCol: Int = 0x6d4c41, armorCol: Int? = null) {
        vb.addBox(cx, y + 0.42f, cz, 0.30f, 0.28f, 0.68f, armorCol ?: coatCol)
        vb.addBox(cx, y + 0.64f, cz + 0.28f, 0.18f, 0.30f, 0.18f, coatCol)
        vb.addBox(cx, y + 0.78f, cz + 0.36f, 0.16f, 0.16f, 0.24f, coatCol)
        arrayOf(-0.10f to -0.24f, 0.10f to -0.24f, -0.10f to 0.24f, 0.10f to 0.24f).forEach { (lx, lz) ->
            vb.addBox(cx + lx, y + 0.16f, cz + lz, 0.08f, 0.32f, 0.08f, coatCol)
        }
    }

    private fun addVoxelShipHull(vb: VoxelBuilder, len: Float, wid: Float, h: Float, hullCol: Int, deckCol: Int = 0x8d6e63) {
        vb.addBox(0f, h * 0.5f, 0f, wid, h, len, hullCol)
        vb.addBox(0f, h + 0.04f, 0f, wid * 0.86f, 0.08f, len * 0.90f, deckCol)
        vb.addBox(0f, h * 0.6f, len * 0.5f + 0.18f, wid * 0.5f, h * 0.7f, 0.36f, hullCol)
    }

    private fun flagTrimColor(flagColor: Int): Int {
        val r = (flagColor shr 16) and 0xFF
        val g = (flagColor shr 8) and 0xFF
        val b = flagColor and 0xFF
        val lum = (r * 299 + g * 587 + b * 114) / 1000
        return if (lum > 180) 0x1E293B else 0xFACC15
    }

    private fun addUnitFlag(
        vb: VoxelBuilder,
        px: Float,
        py: Float,
        pz: Float,
        flagColor: Int,
        scale: Float = 1.0f,
        dirX: Float = -1f
    ) {
        val poleH = 0.78f * scale
        val s = scale
        val trim = flagTrimColor(flagColor)
        // Base collar & wooden/brass staff
        vb.addBox(px, py + 0.04f * s, pz, 0.09f * s, 0.08f * s, 0.09f * s, 0x3E2723)
        vb.addBox(px, py + poleH * 0.5f, pz, 0.05f * s, poleH, 0.05f * s, 0x5D4037)
        // Gold spear finial
        vb.addBox(px, py + poleH + 0.04f * s, pz, 0.08f * s, 0.08f * s, 0.08f * s, 0xFACC15)
        // Two-segment waving nation banner with trim stripe
        val b1x = px + dirX * 0.14f * s
        val b2x = px + dirX * 0.30f * s
        val flagY = py + poleH - 0.15f * s
        vb.addBox(b1x, flagY, pz, 0.22f * s, 0.24f * s, 0.045f * s, flagColor)
        vb.addBox(b2x, flagY - 0.02f * s, pz + 0.03f * s, 0.15f * s, 0.19f * s, 0.045f * s, flagColor)
        vb.addBox(b1x, flagY, pz, 0.23f * s, 0.055f * s, 0.055f * s, trim)
    }

    fun buildUnitInto(vb: VoxelBuilder, unitId: VoxelUnitId, nationColor: Int? = null) {
        val accent = nationColor ?: 0xc62828
        when (unitId) {
            // CIVILIAN & EXPANSION
            VoxelUnitId.SETTLERS -> {
                vb.addBox(0f, 0.30f, -0.1f, 0.68f, 0.16f, 1.05f, 0x795548)
                vb.addBox(0f, 0.62f, -0.1f, 0.64f, 0.52f, 0.95f, 0xf5f0e6)
                arrayOf(-0.36f to -0.45f, 0.36f to -0.45f, -0.36f to 0.25f, 0.36f to 0.25f).forEach { (wx, wz) ->
                    vb.addBox(wx, 0.16f, wz, 0.08f, 0.32f, 0.32f, 0x4e342e)
                }
                addVoxelSoldier(vb, 0.45f, 0f, 0.45f, nationColor ?: 0x1976d2, 0xf1c27d, 0x5d4037, 0x8d6e63, 0.85f)
                addUnitFlag(vb, -0.32f, 0.38f, -0.48f, accent, 0.92f)
            }
            VoxelUnitId.WORKERS -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0xd97706, 0xf1c27d, 0x455a64, 0xfacc15, 1.0f)
                vb.addBox(0.28f, 0.45f, 0.12f, 0.06f, 0.75f, 0.06f, 0x5d4037)
                vb.addBox(0.28f, 0.80f, 0.12f, 0.28f, 0.08f, 0.08f, 0x90a4ae)
                addUnitFlag(vb, -0.30f, 0f, -0.16f, accent, 1.0f)
            }
            VoxelUnitId.ENGINEERS -> {
                vb.addBox(0f, 0.18f, 0f, 0.88f, 0.20f, 1.05f, 0x263238)
                vb.addBox(0f, 0.46f, -0.08f, 0.72f, 0.38f, 0.78f, 0xeab308)
                vb.addBox(0f, 0.78f, -0.15f, 0.56f, 0.32f, 0.48f, 0x38bdf8)
                vb.addBox(0f, 0.28f, 0.62f, 0.96f, 0.34f, 0.14f, 0xca8a04)
                addUnitFlag(vb, -0.32f, 0.62f, -0.42f, accent, 0.90f)
            }
            VoxelUnitId.EXPLORER -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0x2e7d32, 0xf1c27d, 0x5d4037, 0x795548, 1.0f)
                vb.addBox(0f, 0.50f, -0.16f, 0.26f, 0.34f, 0.16f, 0x8d6e63)
                vb.addBox(0.22f, 0.64f, 0.18f, 0.08f, 0.08f, 0.28f, 0xfbc02d)
                addUnitFlag(vb, -0.30f, 0f, -0.18f, accent, 1.0f)
            }
            VoxelUnitId.DIPLOMAT -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0x6a1b9a, 0xf1c27d, 0x311b92, 0xfbc02d, 1.0f)
                vb.addBox(0.24f, 0.52f, 0.14f, 0.10f, 0.24f, 0.10f, 0xfff8e1)
                addUnitFlag(vb, -0.30f, 0f, -0.14f, accent, 1.02f)
            }
            VoxelUnitId.SPY -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, 0x1f2937, 0xf1c27d, 0x111827, 0x111827, 1.0f)
                vb.addBox(0f, 0.86f, 0f, 0.36f, 0.05f, 0.36f, 0x111827)
                addUnitFlag(vb, -0.30f, 0f, -0.14f, accent, 0.90f)
            }
            VoxelUnitId.CARAVAN -> {
                addVoxelHorse(vb, -0.15f, 0f, 0f, 0xc29b61)
                vb.addBox(-0.15f, 0.66f, 0f, 0.48f, 0.28f, 0.44f, 0x8d6e63)
                vb.addBox(-0.15f, 0.84f, 0f, 0.34f, 0.14f, 0.30f, accent)
                addVoxelSoldier(vb, 0.38f, 0f, 0.25f, 0xf59e0b, 0xf1c27d, 0x78350f, 0xfef3c7, 0.85f)
                addUnitFlag(vb, -0.38f, 0.55f, -0.30f, accent, 0.90f)
            }
            VoxelUnitId.FREIGHT -> {
                vb.addBox(0f, 0.22f, 0f, 0.72f, 0.22f, 1.45f, 0x37474f)
                vb.addBox(0f, 0.56f, -0.20f, 0.74f, 0.50f, 0.96f, nationColor ?: 0xe11d48)
                vb.addBox(0f, 0.48f, 0.48f, 0.68f, 0.38f, 0.38f, 0xf8fafc)
                vb.addBox(0f, 0.52f, 0.68f, 0.56f, 0.18f, 0.04f, 0x38bdf8)
                addUnitFlag(vb, -0.32f, 0.72f, -0.58f, accent, 0.85f)
            }
            VoxelUnitId.BARBARIAN_LEADER -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, 0x7f1d1d, 0xf1c27d, 0x451a03, 0x78716c, 1.08f)
                vb.addBox(-0.18f, 1.04f, 0f, 0.08f, 0.18f, 0.08f, 0xfef3c7)
                vb.addBox(0.18f, 1.04f, 0f, 0.08f, 0.18f, 0.08f, 0xfef3c7)
                addUnitFlag(vb, -0.28f, 0.15f, -0.10f, accent, 1.18f)
            }

            // ANCIENT & MEDIEVAL INFANTRY
            VoxelUnitId.WARRIORS -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0x8d6e63, 0xf1c27d, 0x5d4037, null, 1.0f)
                vb.addBox(0.26f, 0.58f, 0.16f, 0.12f, 0.44f, 0.12f, 0x4e342e)
                addUnitFlag(vb, -0.30f, 0f, -0.14f, accent, 1.05f)
            }
            VoxelUnitId.PHALANX -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0xb45309, 0xf1c27d, 0x78350f, 0xd97706, 1.0f)
                vb.addBox(0f, 1.02f, 0f, 0.10f, 0.16f, 0.26f, accent)
                vb.addBox(-0.24f, 0.52f, 0.14f, 0.08f, 0.44f, 0.44f, 0xf59e0b)
                vb.addBox(0.24f, 0.75f, 0.12f, 0.06f, 1.35f, 0.06f, 0x795548)
                addUnitFlag(vb, -0.30f, 0f, -0.22f, accent, 1.05f)
            }
            VoxelUnitId.ARCHERS -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0x2e7d32, 0xf1c27d, 0x4e342e, 0x1b5e20, 1.0f)
                vb.addBox(0.24f, 0.55f, 0.20f, 0.06f, 0.65f, 0.14f, 0x8d6e63)
                vb.addBox(0f, 0.56f, -0.16f, 0.14f, 0.36f, 0.12f, 0x795548)
                addUnitFlag(vb, -0.30f, 0f, -0.14f, accent, 1.02f)
            }
            VoxelUnitId.LEGION -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0xb91c1c, 0xf1c27d, 0x78350f, 0x9ca3af, 1.0f)
                vb.addBox(-0.24f, 0.50f, 0.14f, 0.08f, 0.52f, 0.38f, accent)
                vb.addBox(-0.26f, 0.50f, 0.14f, 0.06f, 0.18f, 0.18f, 0xfacc15)
                vb.addBox(0.24f, 0.56f, 0.20f, 0.06f, 0.42f, 0.06f, 0xcbd5e1)
                addUnitFlag(vb, -0.28f, 0.24f, -0.24f, accent, 1.05f)
            }
            VoxelUnitId.PIKEMEN -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0x64748b, 0xf1c27d, 0x334155, 0x94a3b8, 1.0f)
                vb.addBox(0.24f, 0.90f, 0.10f, 0.06f, 1.65f, 0.06f, 0x5d4037)
                vb.addBox(0.24f, 1.74f, 0.10f, 0.08f, 0.18f, 0.08f, 0xe2e8f0)
                addUnitFlag(vb, -0.30f, 0f, -0.18f, accent, 1.05f)
            }
            VoxelUnitId.ALPINE_TROOPS -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, 0xf1f5f9, 0xf1c27d, 0xcbd5e1, 0xe2e8f0, 1.0f)
                vb.addBox(-0.10f, 0.03f, 0.08f, 0.12f, 0.05f, 0.85f, 0x1e293b)
                vb.addBox(0.10f, 0.03f, 0.08f, 0.12f, 0.05f, 0.85f, 0x1e293b)
                vb.addBox(0.22f, 0.54f, 0.22f, 0.07f, 0.09f, 0.56f, 0x334155)
                addUnitFlag(vb, -0.30f, 0f, -0.22f, accent, 1.05f)
            }

            // MOUNTED & CAVALRY
            VoxelUnitId.HORSEMEN -> {
                addVoxelHorse(vb, 0f, 0f, 0f, 0x795548)
                addVoxelSoldier(vb, 0f, 0.45f, -0.04f, nationColor ?: 0xd97706, 0xf1c27d, 0x5d4037, 0xb45309, 0.82f)
                vb.addBox(0.22f, 0.95f, 0.10f, 0.06f, 1.15f, 0.06f, 0x5d4037)
                addUnitFlag(vb, -0.24f, 0.54f, -0.26f, accent, 0.95f)
            }
            VoxelUnitId.CHARIOT -> {
                addVoxelHorse(vb, 0f, 0f, 0.42f, 0x8d6e63)
                vb.addBox(0f, 0.30f, -0.35f, 0.64f, 0.36f, 0.52f, 0xb45309)
                vb.addBox(-0.36f, 0.22f, -0.35f, 0.08f, 0.44f, 0.44f, 0x78350f)
                vb.addBox(0.36f, 0.22f, -0.35f, 0.08f, 0.44f, 0.44f, 0x78350f)
                addVoxelSoldier(vb, 0f, 0.25f, -0.35f, accent, 0xf1c27d, 0x78350f, 0xf59e0b, 0.82f)
                addUnitFlag(vb, -0.30f, 0.42f, -0.56f, accent, 0.95f)
            }
            VoxelUnitId.KNIGHTS -> {
                addVoxelHorse(vb, 0f, 0f, 0f, 0xcbd5e1, 0x94a3b8)
                addVoxelSoldier(vb, 0f, 0.46f, -0.04f, 0x64748b, 0xcbd5e1, 0x475569, 0x94a3b8, 0.85f)
                vb.addBox(-0.24f, 0.85f, 0.06f, 0.08f, 0.38f, 0.30f, accent)
                vb.addBox(0.24f, 1.00f, 0.15f, 0.07f, 1.45f, 0.07f, 0xcbd5e1)
                addUnitFlag(vb, -0.24f, 0.56f, -0.26f, accent, 0.98f)
            }
            VoxelUnitId.DRAGOONS -> {
                addVoxelHorse(vb, 0f, 0f, 0f, 0x5d4037)
                addVoxelSoldier(vb, 0f, 0.45f, -0.04f, nationColor ?: 0x1d4ed8, 0xf1c27d, 0xf8fafc, 0x1e293b, 0.82f)
                vb.addBox(0.22f, 0.82f, 0.20f, 0.07f, 0.08f, 0.56f, 0x451a03)
                addUnitFlag(vb, -0.24f, 0.54f, -0.26f, accent, 0.95f)
            }
            VoxelUnitId.CAVALRY -> {
                addVoxelHorse(vb, 0f, 0f, 0f, 0x3e2723)
                addVoxelSoldier(vb, 0f, 0.45f, -0.04f, nationColor ?: 0x1e3a8a, 0xf1c27d, 0x1e293b, 0xfbbf24, 0.84f)
                vb.addBox(0.22f, 0.92f, 0.18f, 0.06f, 0.48f, 0.06f, 0xe2e8f0)
                addUnitFlag(vb, -0.24f, 0.54f, -0.26f, accent, 0.95f)
            }

            // GUNPOWDER & MODERN INFANTRY
            VoxelUnitId.MUSKETEERS -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0x1d4ed8, 0xf1c27d, 0xe2e8f0, 0x1e293b, 1.0f)
                vb.addBox(0f, 0.92f, 0f, 0.36f, 0.06f, 0.36f, 0x1e293b)
                vb.addBox(0.22f, 0.56f, 0.24f, 0.07f, 0.08f, 0.72f, 0x5d4037)
                addUnitFlag(vb, -0.30f, 0f, -0.16f, accent, 1.05f)
            }
            VoxelUnitId.RIFLEMEN -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0xa16207, 0xf1c27d, 0x713f12, 0x854d0e, 1.0f)
                vb.addBox(0.22f, 0.54f, 0.22f, 0.07f, 0.08f, 0.64f, 0x451a03)
                addUnitFlag(vb, -0.30f, 0f, -0.16f, accent, 1.05f)
            }
            VoxelUnitId.MARINES -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0x3f6212, 0xf1c27d, 0x365314, 0x4d7c0f, 1.0f)
                vb.addBox(0.22f, 0.54f, 0.22f, 0.08f, 0.10f, 0.56f, 0x1f2937)
                addUnitFlag(vb, -0.30f, 0f, -0.16f, accent, 1.05f)
            }
            VoxelUnitId.PARATROOPERS -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, nationColor ?: 0x4b5563, 0xf1c27d, 0x374151, 0x6b7280, 1.0f)
                vb.addBox(0f, 0.50f, -0.18f, 0.28f, 0.38f, 0.16f, 0x9ca3af)
                vb.addBox(0.22f, 0.54f, 0.18f, 0.08f, 0.10f, 0.44f, 0x111827)
                addUnitFlag(vb, -0.30f, 0f, -0.22f, accent, 1.02f)
            }
            VoxelUnitId.PARTISAN -> {
                addVoxelSoldier(vb, 0f, 0f, 0f, 0x57534e, 0xf1c27d, 0x292524, accent, 1.0f)
                vb.addBox(0.22f, 0.54f, 0.20f, 0.07f, 0.09f, 0.52f, 0x451a03)
                addUnitFlag(vb, -0.30f, 0f, -0.16f, accent, 1.02f)
            }

            // SIEGE, ARTILLERY & ARMOR
            VoxelUnitId.CATAPULT -> {
                vb.addBox(0f, 0.20f, 0f, 0.72f, 0.16f, 1.05f, 0x6d4c41)
                vb.addBox(-0.30f, 0.48f, 0.10f, 0.12f, 0.48f, 0.14f, 0x5d4037)
                vb.addBox(0.30f, 0.48f, 0.10f, 0.12f, 0.48f, 0.14f, 0x5d4037)
                vb.addBox(0f, 0.62f, -0.15f, 0.14f, 0.14f, 0.92f, 0x8d6e63)
                vb.addBox(0f, 0.72f, -0.52f, 0.28f, 0.16f, 0.28f, 0x9ca3af)
                addUnitFlag(vb, -0.34f, 0.24f, -0.44f, accent, 0.92f)
            }
            VoxelUnitId.CANNON -> {
                vb.addBox(0f, 0.22f, -0.15f, 0.48f, 0.18f, 0.78f, 0x795548)
                vb.addBox(-0.32f, 0.22f, 0.15f, 0.10f, 0.44f, 0.44f, 0x4e342e)
                vb.addBox(0.32f, 0.22f, 0.15f, 0.10f, 0.44f, 0.44f, 0x4e342e)
                vb.addBox(0f, 0.40f, 0.12f, 0.24f, 0.24f, 0.85f, 0x37474f)
                addUnitFlag(vb, -0.26f, 0.28f, -0.48f, accent, 0.92f)
            }
            VoxelUnitId.ARTILLERY -> {
                vb.addBox(0f, 0.20f, -0.25f, 0.65f, 0.14f, 0.80f, 0x4d7c0f)
                vb.addBox(0f, 0.44f, 0.20f, 0.84f, 0.44f, 0.10f, 0x3f6212)
                vb.addBox(0f, 0.46f, 0.36f, 0.18f, 0.18f, 0.96f, 0x365314)
                addUnitFlag(vb, -0.32f, 0.26f, -0.56f, accent, 0.90f)
            }
            VoxelUnitId.HOWITZER -> {
                vb.addBox(0f, 0.20f, 0f, 0.92f, 0.26f, 1.25f, 0x3f6212)
                vb.addBox(0f, 0.52f, -0.10f, 0.72f, 0.38f, 0.82f, 0x4d7c0f)
                vb.addBox(0f, 0.64f, 0.56f, 0.18f, 0.18f, 0.95f, 0x365314)
                addUnitFlag(vb, -0.32f, 0.66f, -0.42f, accent, 0.88f)
            }
            VoxelUnitId.ARMOR -> {
                vb.addBox(-0.38f, 0.18f, 0f, 0.22f, 0.28f, 1.35f, 0x1e293b)
                vb.addBox(0.38f, 0.18f, 0f, 0.22f, 0.28f, 1.35f, 0x1e293b)
                vb.addBox(0f, 0.30f, 0f, 0.72f, 0.26f, 1.25f, 0x4d7c0f)
                vb.addBox(0f, 0.54f, -0.05f, 0.58f, 0.26f, 0.68f, nationColor ?: 0x3f6212)
                vb.addBox(0f, 0.56f, 0.58f, 0.14f, 0.14f, 0.88f, 0x365314)
                addUnitFlag(vb, -0.26f, 0.62f, -0.36f, accent, 0.85f)
            }
            VoxelUnitId.MECH_INF -> {
                vb.addBox(0f, 0.22f, 0f, 0.84f, 0.24f, 1.30f, 0x334155)
                vb.addBox(0f, 0.46f, 0f, 0.78f, 0.34f, 1.20f, 0x65a30d)
                vb.addBox(0f, 0.70f, 0.10f, 0.42f, 0.18f, 0.44f, 0x4d7c0f)
                vb.addBox(0f, 0.72f, 0.44f, 0.08f, 0.08f, 0.42f, 0x1e293b)
                addUnitFlag(vb, -0.30f, 0.58f, -0.48f, accent, 0.85f)
            }

            // NAVAL FLEET
            VoxelUnitId.TRIREME -> {
                addVoxelShipHull(vb, 1.5f, 0.56f, 0.26f, 0x795548)
                vb.addBox(0f, 0.72f, 0f, 0.08f, 0.95f, 0.08f, 0x5d4037)
                vb.addBox(0f, 0.78f, 0.06f, 0.68f, 0.52f, 0.06f, 0xfef3c7)
                vb.addBox(0f, 0.24f, 0f, 0.96f, 0.05f, 0.85f, 0x8d6e63)
                addUnitFlag(vb, 0f, 0.84f, -0.58f, accent, 0.82f)
            }
            VoxelUnitId.CARAVEL -> {
                addVoxelShipHull(vb, 1.45f, 0.62f, 0.34f, 0x8d6e63)
                vb.addBox(0f, 0.82f, 0.15f, 0.08f, 1.05f, 0.08f, 0x5d4037)
                vb.addBox(0f, 0.88f, 0.20f, 0.58f, 0.62f, 0.06f, 0xf8fafc)
                vb.addBox(0f, 0.48f, -0.45f, 0.54f, 0.22f, 0.42f, 0x6d4c41)
                addUnitFlag(vb, 0f, 0.56f, -0.60f, accent, 0.82f)
            }
            VoxelUnitId.GALLEON -> {
                addVoxelShipHull(vb, 1.65f, 0.72f, 0.42f, 0x5d4037)
                vb.addBox(0f, 0.56f, -0.52f, 0.68f, 0.32f, 0.52f, 0x795548)
                vb.addBox(0f, 0.96f, 0.2f, 0.08f, 1.15f, 0.08f, 0x4e342e)
                vb.addBox(0f, 1.02f, 0.24f, 0.68f, 0.64f, 0.06f, 0xfffbeb)
                addUnitFlag(vb, 0f, 0.68f, -0.72f, accent, 0.85f)
            }
            VoxelUnitId.FRIGATE -> {
                addVoxelShipHull(vb, 1.75f, 0.68f, 0.40f, 0x4e342e)
                arrayOf(-0.45f, 0.05f, 0.50f).forEach { mz ->
                    vb.addBox(0f, 0.95f, mz, 0.07f, 1.1f, 0.07f, 0x3e2723)
                    vb.addBox(0f, 1.00f, mz + 0.04f, 0.62f, 0.56f, 0.05f, 0xf8fafc)
                }
                addUnitFlag(vb, 0f, 0.46f, -0.80f, accent, 0.85f)
            }
            VoxelUnitId.IRONCLAD -> {
                addVoxelShipHull(vb, 1.65f, 0.68f, 0.32f, 0x37474f, 0x546e7a)
                vb.addBox(0f, 0.48f, 0f, 0.54f, 0.26f, 0.92f, 0x455a64)
                vb.addBox(0f, 0.78f, -0.15f, 0.18f, 0.48f, 0.18f, 0x1e293b)
                addUnitFlag(vb, -0.18f, 0.38f, -0.72f, accent, 0.82f)
            }
            VoxelUnitId.TRANSPORT -> {
                addVoxelShipHull(vb, 1.75f, 0.76f, 0.36f, 0x475569, 0x94a3b8)
                vb.addBox(0f, 0.56f, -0.35f, 0.62f, 0.36f, 0.55f, 0xf1f5f9)
                vb.addBox(0f, 0.50f, 0.30f, 0.52f, 0.24f, 0.52f, 0xd97706)
                addUnitFlag(vb, -0.20f, 0.70f, -0.58f, accent, 0.80f)
            }
            VoxelUnitId.DESTROYER -> {
                addVoxelShipHull(vb, 1.80f, 0.52f, 0.28f, 0x64748b, 0x475569)
                vb.addBox(0f, 0.48f, 0.05f, 0.34f, 0.36f, 0.64f, 0x94a3b8)
                vb.addBox(0f, 0.40f, 0.56f, 0.22f, 0.18f, 0.24f, 0xcbd5e1)
                addUnitFlag(vb, 0f, 0.34f, -0.80f, accent, 0.80f)
            }
            VoxelUnitId.CRUISER -> {
                addVoxelShipHull(vb, 1.90f, 0.58f, 0.32f, 0x64748b, 0x475569)
                vb.addBox(0f, 0.52f, 0f, 0.38f, 0.40f, 0.74f, 0x94a3b8)
                vb.addBox(0f, 0.44f, 0.60f, 0.26f, 0.18f, 0.28f, 0xcbd5e1)
                vb.addBox(0f, 0.44f, -0.58f, 0.26f, 0.18f, 0.28f, 0xcbd5e1)
                addUnitFlag(vb, 0f, 0.68f, -0.25f, accent, 0.80f)
            }
            VoxelUnitId.AEGIS_CRUISER -> {
                addVoxelShipHull(vb, 1.90f, 0.60f, 0.34f, 0x475569, 0x334155)
                vb.addBox(0f, 0.58f, 0f, 0.42f, 0.52f, 0.76f, 0x94a3b8)
                vb.addBox(0f, 0.62f, 0.39f, 0.24f, 0.22f, 0.06f, 0x38bdf8)
                vb.addBox(0f, 0.42f, 0.62f, 0.32f, 0.14f, 0.32f, 0xcbd5e1)
                addUnitFlag(vb, 0f, 0.80f, -0.30f, accent, 0.80f)
            }
            VoxelUnitId.BATTLESHIP -> {
                addVoxelShipHull(vb, 2.05f, 0.74f, 0.38f, 0x475569, 0x334155)
                vb.addBox(0f, 0.60f, -0.05f, 0.44f, 0.48f, 0.82f, 0x64748b)
                vb.addBox(0f, 0.48f, 0.64f, 0.34f, 0.22f, 0.34f, 0x94a3b8)
                vb.addBox(0f, 0.48f, -0.66f, 0.34f, 0.22f, 0.34f, 0x94a3b8)
                vb.addBox(0f, 0.50f, 0.88f, 0.12f, 0.08f, 0.35f, 0xcbd5e1)
                addUnitFlag(vb, 0f, 0.80f, -0.35f, accent, 0.85f)
            }
            VoxelUnitId.CARRIER -> {
                addVoxelShipHull(vb, 2.15f, 0.88f, 0.42f, 0x334155, 0x1e293b)
                vb.addBox(0f, 0.48f, 0f, 0.98f, 0.10f, 2.15f, 0x475569)
                vb.addBox(0f, 0.54f, 0f, 0.10f, 0.02f, 2.00f, 0xfacc15)
                vb.addBox(0.36f, 0.72f, -0.25f, 0.22f, 0.42f, 0.48f, 0x94a3b8)
                vb.addBox(-0.18f, 0.58f, 0.45f, 0.26f, 0.10f, 0.32f, 0xcbd5e1)
                addUnitFlag(vb, 0.36f, 0.90f, -0.40f, accent, 0.82f)
            }
            VoxelUnitId.SUBMARINE -> {
                vb.addBox(0f, 0.18f, 0f, 0.44f, 0.28f, 1.75f, 0x1e293b)
                vb.addBox(0f, 0.42f, 0.12f, 0.18f, 0.28f, 0.42f, 0x334155)
                vb.addBox(0f, 0.64f, 0.16f, 0.05f, 0.22f, 0.05f, 0x94a3b8)
                addUnitFlag(vb, -0.02f, 0.52f, -0.02f, accent, 0.75f)
            }

            // AIR & MISSILES
            VoxelUnitId.FIGHTER -> {
                vb.addBox(0f, 0.25f, 0f, 0.24f, 0.22f, 1.35f, 0x94a3b8)
                vb.addBox(0f, 0.24f, 0.05f, 1.45f, 0.08f, 0.42f, 0xcbd5e1)
                vb.addBox(0f, 0.44f, -0.55f, 0.08f, 0.30f, 0.26f, accent)
                vb.addBox(0f, 0.38f, 0.22f, 0.16f, 0.14f, 0.36f, 0x38bdf8)
                addUnitFlag(vb, 0f, 0.55f, -0.60f, accent, 0.65f)
            }
            VoxelUnitId.BOMBER -> {
                vb.addBox(0f, 0.30f, 0f, 0.34f, 0.30f, 1.65f, 0x475569)
                vb.addBox(0f, 0.32f, 0.10f, 1.95f, 0.10f, 0.52f, 0x64748b)
                vb.addBox(0f, 0.54f, -0.68f, 0.10f, 0.38f, 0.32f, 0x334155)
                vb.addBox(0f, 0.42f, 0.45f, 0.24f, 0.16f, 0.32f, 0x38bdf8)
                addUnitFlag(vb, 0f, 0.68f, -0.74f, accent, 0.68f)
            }
            VoxelUnitId.HELICOPTER -> {
                vb.addBox(0f, 0.30f, 0.10f, 0.42f, 0.34f, 0.95f, 0x3f6212)
                vb.addBox(0f, 0.34f, -0.58f, 0.14f, 0.16f, 0.72f, 0x4d7c0f)
                vb.addBox(0f, 0.36f, 0.45f, 0.32f, 0.18f, 0.28f, 0x38bdf8)
                addUnitFlag(vb, 0f, 0.24f, -0.88f, accent, 0.58f)
            }
            VoxelUnitId.AWACS -> {
                vb.addBox(0f, 0.30f, 0f, 0.30f, 0.28f, 1.65f, 0xe2e8f0)
                vb.addBox(0f, 0.30f, 0.05f, 1.85f, 0.08f, 0.46f, 0xcbd5e1)
                vb.addBox(0f, 0.62f, -0.10f, 0.72f, 0.12f, 0.72f, 0x1e293b)
                vb.addBox(0f, 0.64f, -0.10f, 0.42f, 0.14f, 0.42f, 0xf8fafc)
                addUnitFlag(vb, 0f, 0.40f, -0.76f, accent, 0.68f)
            }
            VoxelUnitId.STEALTH_FIGHTER -> {
                vb.addBox(0f, 0.22f, 0f, 0.36f, 0.18f, 1.35f, 0x1e293b)
                vb.addBox(0f, 0.20f, -0.12f, 1.40f, 0.08f, 0.62f, 0x111827)
                vb.addBox(-0.18f, 0.38f, -0.52f, 0.08f, 0.24f, 0.24f, 0x334155)
                vb.addBox(0.18f, 0.38f, -0.52f, 0.08f, 0.24f, 0.24f, 0x334155)
                addUnitFlag(vb, -0.18f, 0.48f, -0.56f, accent, 0.62f)
            }
            VoxelUnitId.STEALTH_BOMBER -> {
                vb.addBox(0f, 0.22f, 0.10f, 2.05f, 0.12f, 0.68f, 0x111827)
                vb.addBox(0f, 0.26f, 0.22f, 0.72f, 0.16f, 0.54f, 0x1e293b)
                vb.addBox(0f, 0.28f, 0.40f, 0.30f, 0.12f, 0.24f, 0x38bdf8)
                addUnitFlag(vb, 0f, 0.28f, -0.22f, accent, 0.65f)
            }
            VoxelUnitId.CRUISE_MISSILE -> {
                vb.addBox(0f, 0.25f, 0f, 0.22f, 0.22f, 1.25f, 0xf8fafc)
                vb.addBox(0f, 0.25f, 0.56f, 0.18f, 0.18f, 0.24f, 0xef4444)
                vb.addBox(0f, 0.25f, 0f, 0.85f, 0.06f, 0.28f, 0xcbd5e1)
                addUnitFlag(vb, 0f, 0.34f, -0.52f, accent, 0.65f)
            }
            VoxelUnitId.NUCLEAR -> {
                vb.addBox(0f, 0.68f, 0f, 0.36f, 1.25f, 0.36f, 0xf8fafc)
                vb.addBox(0f, 1.40f, 0f, 0.26f, 0.28f, 0.26f, 0xdc2626)
                vb.addBox(0f, 0.18f, 0f, 0.64f, 0.28f, 0.14f, 0x374151)
                vb.addBox(0f, 0.18f, 0f, 0.14f, 0.28f, 0.64f, 0x374151)
                addUnitFlag(vb, -0.34f, 0f, -0.34f, accent, 0.92f)
            }
        }
    }

    fun buildHeliRotor(vb: VoxelBuilder) {
        vb.addBox(0f, 0f, 0f, 1.65f, 0.05f, 0.12f, 0x1e293b)
        vb.addBox(0f, 0f, 0f, 0.12f, 0.05f, 1.65f, 0x1e293b)
    }
}
