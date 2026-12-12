package com.example.freeciv.ui

enum class SoloTopologyMode(val label: String, val serverValue: String) {
    OVERHEAD_RECT("Overhead Rect", ""),
    ISOMETRIC("Isometric", "ISO"),
    HEX("Hex", "HEX"),
    ISO_HEX("Iso-Hex", "ISO|HEX")
}

enum class SoloWrapMode(val label: String, val serverValue: String) {
    FLAT("Flat World", ""),
    WRAP_X("East-West (Cylinder)", "WRAPX"),
    WRAP_Y("North-South", "WRAPY"),
    TORUS("East-West & North-South (Torus)", "WRAPX|WRAPY")
}

enum class SoloGeneratorMode(val label: String, val serverValue: String) {
    RANDOM("Random Islands", "RANDOM"),
    FRACTAL("Fractal Continents", "FRACTAL"),
    ISLAND("Separate Islands", "ISLAND"),
    FAIR("Fair Balanced", "FAIR"),
    FRACTURE("Tectonic Fracture", "FRACTURE")
}

enum class SoloBarbarianMode(val label: String, val serverValue: String) {
    DISABLED("Disabled", "DISABLED"),
    HUTS_ONLY("Huts Only", "HUTS_ONLY"),
    NORMAL("Normal", "NORMAL"),
    FREQUENT("Frequent", "FREQUENT"),
    HORDES("Hordes", "HORDES")
}

enum class SoloNationsetMode(val label: String, val serverValue: String) {
    ALL("All Nations", "all"),
    CORE("Core Nations", "core")
}

data class SoloLaunchConfig(
    val playerName: String = "Player",
    val ruleset: String = "civ2civ3",
    val mapSizeKb: Int = 1,
    val aiCount: Int = 3,
    val aiDifficulty: String = "normal",
    val topology: SoloTopologyMode = SoloTopologyMode.OVERHEAD_RECT,
    val wrap: SoloWrapMode = SoloWrapMode.WRAP_X,
    val generator: SoloGeneratorMode = SoloGeneratorMode.RANDOM,
    val landmassPct: Int = 30,
    val temperaturePct: Int = 50,
    val wetnessPct: Int = 50,
    val steepnessPct: Int = 30,
    val tinyIsles: Boolean = false,
    val separatePoles: Boolean = true,
    val specialsPerMil: Int = 250,
    val hutsCount: Int = 15,
    val fogOfWar: Boolean = true,
    val barbarians: SoloBarbarianMode = SoloBarbarianMode.NORMAL,
    val scienceboxPct: Int = 100,
    val techLevel: Int = 0,
    val startUnits: String = "ccwwx",
    val startCity: Boolean = false,
    val nationset: SoloNationsetMode = SoloNationsetMode.ALL,
    val pauseInLobby: Boolean = false,
    val preferredNationRuleName: String = "",
    val preferredNationDisplay: String = "Random",
    val preferredLeaderName: String = "",
    val preferredLeaderIsMale: Boolean = true,
    val preferredStyleName: String = ""
)

object SoloServerSettingsHelper {
    val startUnitPresets = listOf(
        "ccwwx" to "Standard (2 Settlers, 2 Workers, Explorer)",
        "c" to "Classic (1 Settler)",
        "ccwwwxxd" to "Expanded (2 Settlers, 3 Workers, 2 Explorers, Defender)",
        "cccwwwxxxdd" to "Empire Builder"
    )

    fun buildSettingCommands(config: SoloLaunchConfig): List<String> {
        val safeStartUnits = sanitizeStartUnits(config.startUnits)
        val mapSize = config.mapSizeKb.coerceIn(1, 20)
        val playersFill = (config.aiCount + 1).coerceIn(2, 30)
        return listOf(
            "set topology \"${config.topology.serverValue}\"",
            "set wrap \"${config.wrap.serverValue}\"",
            "set generator ${config.generator.serverValue}",
            "set size $mapSize",
            "set landmass ${config.landmassPct.coerceIn(15, 85)}",
            "set temperature ${config.temperaturePct.coerceIn(0, 100)}",
            "set wetness ${config.wetnessPct.coerceIn(0, 100)}",
            "set steepness ${config.steepnessPct.coerceIn(0, 100)}",
            "set tinyisles ${if (config.tinyIsles) "ENABLED" else "DISABLED"}",
            "set separatepoles ${if (config.separatePoles) "ENABLED" else "DISABLED"}",
            "set specials ${config.specialsPerMil.coerceIn(0, 1000)}",
            "set huts ${config.hutsCount.coerceIn(0, 500)}",
            "set fogofwar ${if (config.fogOfWar) "ENABLED" else "DISABLED"}",
            "set barbarians ${config.barbarians.serverValue}",
            "set sciencebox ${config.scienceboxPct.coerceIn(1, 1000)}",
            "set techlevel ${config.techLevel.coerceIn(0, 50)}",
            "set startunits \"$safeStartUnits\"",
            "set startcity ${if (config.startCity) "ENABLED" else "DISABLED"}",
            "set nationset \"${config.nationset.serverValue}\"",
            "set aifill $playersFill",
            config.aiDifficulty.lowercase().ifBlank { "normal" }
        )
    }

    fun buildInitScript(config: SoloLaunchConfig): String = buildString {
        buildSettingCommands(config).forEach { cmd ->
            appendLine(cmd)
        }
        appendLine("cmdlevel hack first")
    }

    fun sanitizeStartUnits(raw: String): String {
        val allowed = setOf('c', 'w', 'x', 'd', 'a', 'f', 'k', 's', 'S', 'g', 't')
        val filtered = raw.filter { it in allowed }
        return filtered.ifBlank { "ccwwx" }
    }
}
