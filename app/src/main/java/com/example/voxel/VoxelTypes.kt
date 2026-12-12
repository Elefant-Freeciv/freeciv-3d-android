package com.example.voxel

enum class MatchStyle {
    NONE, BOOL, FULL
}

enum class UnitDomain {
    LAND, SEA, AIR
}

enum class VoxelTileId(
    val num: String,
    val displayName: String,
    val badgeColorHex: Long,
    val isWater: Boolean,
    val description: String
) {
    FOREST("01", "Forest", 0xFF388E3C, false, "Multi-canopy evergreen & autumn trees, logs & ferns"),
    MEADOW("02", "Grassland", 0xFF7CB342, false, "Stepped lush meadow, boulders, shrubs & wildflowers"),
    PLAINS("03", "Plains", 0xFFB59A3A, false, "Golden-olive steppe, acacia trees, wheat & outcrops"),
    JUNGLE("04", "Jungle", 0xFF1B6E2D, false, "Towering rainforest canopy, vines & tropical floor"),
    HILLS("05", "Hills", 0xFF689F38, false, "Contour-stepped green hills, valley trail & shrubs"),
    MOUNTAINS("06", "Mountains", 0xFF607D8B, false, "Jagged snow-capped granite peaks, tarn & cabin"),
    DESERT("07", "Desert", 0xFFD9822B, false, "Layered sand dunes, terracotta mesas & palm oasis"),
    SWAMP("08", "Swamp", 0xFF4A6B3B, false, "Murky moss-rimmed water, cypresses & lily pads"),
    TUNDRA("09", "Tundra", 0xFF8C6D46, false, "Permafrost lichen, snowdrifts, cairn & camp tent"),
    ICE("10", "Glacier", 0xFF29B6F6, false, "Translucent ice spires, crevasse & penguins"),
    COAST("11", "Ocean (Coast)", 0xFF0097A7, true, "Dynamic grassy/sandy shore hugging adjacent land"),
    LAKE("12", "Lake", 0xFF0288D1, true, "Freshwater inland basin with reedy banks & shallows"),
    OCEAN("13", "Deep Ocean", 0xFF1565C0, true, "Translucent abyssal water, seamount & whitecaps"),
    CITY("14", "Metropolis", 0xFF546E7A, false, "Modern skyscrapers, brick mid-rises & central park"),
    ANCIENT("15", "Ancient City", 0xFFC89B3C, false, "Colonnaded marble temple, amphitheater & obelisk"),
    MEDIEVAL("16", "Medieval Town", 0xFF6D4C41, false, "Castle keep, guildhall spire, Tudor homes & market"),
    HOMESTEAD("17", "Pastoral Homestead", 0xFF8D6E63, false, "Timber cottages, fenced garden plots & sheep"),
    WATERMILL("18", "Watermill Farm", 0xFFD4A024, false, "Stone watermill with turning wheel & wheat"),
    REDBARN("19", "Red Barn Cropland", 0xFFC62828, false, "Twin red barns with silos, crop rows & tractor");

    val isLand: Boolean get() = this != OCEAN && this != COAST && this != LAKE
}

enum class VoxelExtraId(val id: String, val displayName: String, val category: String, val desc: String) {
    ROAD("road", "Road", "Infrastructure", "Cobbled & gravel road"),
    RAILROAD("railroad", "Railroad", "Infrastructure", "Timber ties & steel rails"),
    MAGLEV("maglev", "MagLev", "Infrastructure", "Elevated cyan guideway"),
    RIVER("river", "River", "Infrastructure", "Winding freshwater stream"),
    CANAL("canal", "Canal", "Infrastructure", "Stone-walled ship canal"),
    BRIDGE("bridge", "Bridge / Quay", "Infrastructure", "Arched stone & timber span"),
    IRRIGATION("irrigation", "Irrigation", "Agriculture & Extraction", "Water ditches & green strips"),
    FARMLAND("farmland", "Farmland", "Agriculture & Extraction", "Irrigated wheat & crop rows"),
    MINE("mine", "Mine", "Agriculture & Extraction", "Mine shaft, cart & ore heap"),
    OIL_WELL("oil_well", "Oil Well", "Agriculture & Extraction", "Pumpjack & storage tank"),
    OIL_PLATFORM("oil_platform", "Oil Platform", "Agriculture & Extraction", "Offshore steel rig & derrick"),
    FORT("fort", "Fort", "Bases & Outposts", "Wooden palisade & tower"),
    FORTRESS("fortress", "Fortress", "Bases & Outposts", "Stone bastion & banner"),
    CASTLE("castle", "Castle", "Bases & Outposts", "Fortified keep & gatehouse"),
    BUNKER("bunker", "Bunker", "Bases & Outposts", "Reinforced concrete pillbox"),
    AIRSTRIP("airstrip", "Airstrip", "Bases & Outposts", "Runway strip & windsock"),
    AIRBASE("airbase", "Airbase", "Bases & Outposts", "Hangar, tower & radar dish"),
    BUOY("buoy", "Buoy", "Bases & Outposts", "Floating maritime beacon"),
    HIDEOUT("hideout", "Hideout", "Bases & Outposts", "Camouflaged ranger camp"),
    VILLAGE("village", "Tribe Village", "Sites & Hazards", "Thatched huts & totem"),
    RUINS("ruins", "Ruins", "Sites & Hazards", "Mossy broken stone pillars"),
    POLLUTION("pollution", "Pollution", "Sites & Hazards", "Toxic sludge & smokestack"),
    FALLOUT("fallout", "Fallout", "Sites & Hazards", "Glowing radioactive craters");
}

enum class VoxelUnitId(
    val id: String,
    val displayName: String,
    val category: String,
    val domain: UnitDomain,
    val desc: String
) {
    // Civilian & Expansion
    SETTLERS("settlers", "Settlers", "Civilian & Expansion", UnitDomain.LAND, "Covered pioneer wagon"),
    WORKERS("workers", "Workers", "Civilian & Expansion", UnitDomain.LAND, "Pickaxe & shovel crew"),
    ENGINEERS("engineers", "Engineers", "Civilian & Expansion", UnitDomain.LAND, "Yellow bulldozer"),
    EXPLORER("explorer", "Explorer", "Civilian & Expansion", UnitDomain.LAND, "Pack, hat & spyglass"),
    DIPLOMAT("diplomat", "Diplomat", "Civilian & Expansion", UnitDomain.LAND, "Scroll & formal coat"),
    SPY("spy", "Spy", "Civilian & Expansion", UnitDomain.LAND, "Trenchcoat & fedora"),
    CARAVAN("caravan", "Caravan", "Civilian & Expansion", UnitDomain.LAND, "Pack camel & trade crates"),
    FREIGHT("freight", "Freight", "Civilian & Expansion", UnitDomain.LAND, "Heavy cargo truck"),
    BARBARIAN_LEADER("barbarian_leader", "Barbarian Leader", "Civilian & Expansion", UnitDomain.LAND, "Horned helm & banner"),

    // Ancient & Medieval Infantry
    WARRIORS("warriors", "Warriors", "Ancient & Medieval Infantry", UnitDomain.LAND, "Club & leather tunic"),
    PHALANX("phalanx", "Phalanx", "Ancient & Medieval Infantry", UnitDomain.LAND, "Bronze hoplite & spear"),
    ARCHERS("archers", "Archers", "Ancient & Medieval Infantry", UnitDomain.LAND, "Longbow & quiver"),
    LEGION("legion", "Legion", "Ancient & Medieval Infantry", UnitDomain.LAND, "Roman scutum & gladius"),
    PIKEMEN("pikemen", "Pikemen", "Ancient & Medieval Infantry", UnitDomain.LAND, "Steel plate & tall pike"),
    ALPINE_TROOPS("alpine_troops", "Alpine Troops", "Ancient & Medieval Infantry", UnitDomain.LAND, "Snow parka & skis"),

    // Mounted & Cavalry
    HORSEMEN("horsemen", "Horsemen", "Mounted & Cavalry", UnitDomain.LAND, "Light spear rider"),
    CHARIOT("chariot", "Chariot", "Mounted & Cavalry", UnitDomain.LAND, "Bronze two-wheel chariot"),
    KNIGHTS("knights", "Knights", "Mounted & Cavalry", UnitDomain.LAND, "Armored steed & lance"),
    DRAGOONS("dragoons", "Dragoons", "Mounted & Cavalry", UnitDomain.LAND, "Mounted carbineer"),
    CAVALRY("cavalry", "Cavalry", "Mounted & Cavalry", UnitDomain.LAND, "Sabre cavalry trooper"),

    // Gunpowder & Modern Infantry
    MUSKETEERS("musketeers", "Musketeers", "Gunpowder & Modern Infantry", UnitDomain.LAND, "Plumed hat & musket"),
    RIFLEMEN("riflemen", "Riflemen", "Gunpowder & Modern Infantry", UnitDomain.LAND, "Khaki infantry & rifle"),
    MARINES("marines", "Marines", "Gunpowder & Modern Infantry", UnitDomain.LAND, "Camo amphibious troop"),
    PARATROOPERS("paratroopers", "Paratroopers", "Gunpowder & Modern Infantry", UnitDomain.LAND, "Jump pack & SMG"),
    PARTISAN("partisan", "Partisan", "Gunpowder & Modern Infantry", UnitDomain.LAND, "Beret & bandolier"),

    // Siege, Artillery & Armor
    CATAPULT("catapult", "Catapult", "Siege, Artillery & Armor", UnitDomain.LAND, "Timber siege thrower"),
    CANNON("cannon", "Cannon", "Siege, Artillery & Armor", UnitDomain.LAND, "Iron barrel on carriage"),
    ARTILLERY("artillery", "Artillery", "Siege, Artillery & Armor", UnitDomain.LAND, "Field gun & shield"),
    HOWITZER("howitzer", "Howitzer", "Siege, Artillery & Armor", UnitDomain.LAND, "Self-propelled SPG"),
    ARMOR("armor", "Armor", "Siege, Artillery & Armor", UnitDomain.LAND, "Main battle tank"),
    MECH_INF("mech_inf", "Mech. Inf.", "Siege, Artillery & Armor", UnitDomain.LAND, "Armored IFV carrier"),

    // Naval Fleet
    TRIREME("trireme", "Trireme", "Naval Fleet", UnitDomain.SEA, "Oared wooden galley"),
    CARAVEL("caravel", "Caravel", "Naval Fleet", UnitDomain.SEA, "Lateen exploration ship"),
    GALLEON("galleon", "Galleon", "Naval Fleet", UnitDomain.SEA, "Multi-decked warship"),
    FRIGATE("frigate", "Frigate", "Naval Fleet", UnitDomain.SEA, "Three-masted warship"),
    IRONCLAD("ironclad", "Ironclad", "Naval Fleet", UnitDomain.SEA, "Armored steam ram"),
    TRANSPORT("transport", "Transport", "Naval Fleet", UnitDomain.SEA, "Troop & cargo steamer"),
    DESTROYER("destroyer", "Destroyer", "Naval Fleet", UnitDomain.SEA, "Fast escort warship"),
    CRUISER("cruiser", "Cruiser", "Naval Fleet", UnitDomain.SEA, "Twin-turret cruiser"),
    AEGIS_CRUISER("aegis_cruiser", "AEGIS Cruiser", "Naval Fleet", UnitDomain.SEA, "Phased-array radar ship"),
    BATTLESHIP("battleship", "Battleship", "Naval Fleet", UnitDomain.SEA, "Triple-turret dreadnought"),
    CARRIER("carrier", "Carrier", "Naval Fleet", UnitDomain.SEA, "Flat-top aircraft carrier"),
    SUBMARINE("submarine", "Submarine", "Naval Fleet", UnitDomain.SEA, "Dark stealth sub"),

    // Air & Missiles
    FIGHTER("fighter", "Fighter", "Air & Missiles", UnitDomain.AIR, "Interceptor aircraft"),
    BOMBER("bomber", "Bomber", "Air & Missiles", UnitDomain.AIR, "Heavy twin-wing bomber"),
    HELICOPTER("helicopter", "Helicopter", "Air & Missiles", UnitDomain.AIR, "Attack gunship"),
    AWACS("awacs", "AWACS", "Air & Missiles", UnitDomain.AIR, "Radar dome jet"),
    STEALTH_FIGHTER("stealth_fighter", "Stealth Fighter", "Air & Missiles", UnitDomain.AIR, "Faceted dark stealth jet"),
    STEALTH_BOMBER("stealth_bomber", "Stealth Bomber", "Air & Missiles", UnitDomain.AIR, "Flying-wing bomber"),
    CRUISE_MISSILE("cruise_missile", "Cruise Missile", "Air & Missiles", UnitDomain.AIR, "Winged strike missile"),
    NUCLEAR("nuclear", "Nuclear", "Air & Missiles", UnitDomain.AIR, "ICBM nuclear missile");

    companion object {
        fun fromFreecivRuleName(name: String): VoxelUnitId {
            val norm = name.lowercase().replace(".", "").replace(" ", "_")
            return entries.firstOrNull { it.id == norm || it.displayName.lowercase().replace(".", "").replace(" ", "_") == norm }
                ?: when {
                    "settler" in norm -> SETTLERS
                    "worker" in norm -> WORKERS
                    "engineer" in norm -> ENGINEERS
                    "warrior" in norm -> WARRIORS
                    "phalanx" in norm -> PHALANX
                    "archer" in norm -> ARCHERS
                    "legion" in norm -> LEGION
                    "pike" in norm -> PIKEMEN
                    "horse" in norm -> HORSEMEN
                    "chariot" in norm -> CHARIOT
                    "knight" in norm -> KNIGHTS
                    "dragoon" in norm -> DRAGOONS
                    "cavalry" in norm -> CAVALRY
                    "musket" in norm -> MUSKETEERS
                    "rifle" in norm -> RIFLEMEN
                    "marine" in norm -> MARINES
                    "para" in norm -> PARATROOPERS
                    "partisan" in norm -> PARTISAN
                    "catapult" in norm -> CATAPULT
                    "cannon" in norm -> CANNON
                    "artillery" in norm -> ARTILLERY
                    "howitzer" in norm -> HOWITZER
                    "armor" in norm || "tank" in norm -> ARMOR
                    "mech" in norm -> MECH_INF
                    "trireme" in norm -> TRIREME
                    "caravel" in norm -> CARAVEL
                    "galleon" in norm -> GALLEON
                    "frigate" in norm -> FRIGATE
                    "ironclad" in norm -> IRONCLAD
                    "transport" in norm -> TRANSPORT
                    "destroyer" in norm -> DESTROYER
                    "aegis" in norm -> AEGIS_CRUISER
                    "cruiser" in norm -> CRUISER
                    "battleship" in norm -> BATTLESHIP
                    "carrier" in norm -> CARRIER
                    "sub" in norm -> SUBMARINE
                    "stealth" in norm && "bomb" in norm -> STEALTH_BOMBER
                    "stealth" in norm -> STEALTH_FIGHTER
                    "fighter" in norm -> FIGHTER
                    "bomber" in norm -> BOMBER
                    "heli" in norm -> HELICOPTER
                    "awacs" in norm -> AWACS
                    "cruise" in norm -> CRUISE_MISSILE
                    "nuc" in norm -> NUCLEAR
                    "explorer" in norm -> EXPLORER
                    "diplomat" in norm -> DIPLOMAT
                    "spy" in norm -> SPY
                    "caravan" in norm -> CARAVAN
                    "freight" in norm -> FREIGHT
                    else -> WARRIORS
                }
        }
    }
}

data class NeighborSet(
    val n: VoxelTileId? = null,
    val e: VoxelTileId? = null,
    val s: VoxelTileId? = null,
    val w: VoxelTileId? = null
)

data class EdgeProfile(
    val h: Float,
    val colors: List<Int>,
    val plinth: String,
    val waterY: Float? = null
)

object VoxelProfiles {
    fun hex(rgb: Int): Int = rgb

    val EDGE_PROFILES: Map<VoxelTileId, EdgeProfile> = mapOf(
        VoxelTileId.FOREST to EdgeProfile(0.26f, listOf(0x558b2f, 0x689f38, 0x4d7c2b), "soil"),
        VoxelTileId.MEADOW to EdgeProfile(0.40f, listOf(0x8bc34a, 0x7cb342, 0x9ccc65), "soil"),
        VoxelTileId.PLAINS to EdgeProfile(0.30f, listOf(0xb8a040, 0xa39338, 0xcbb252), "soil"),
        VoxelTileId.JUNGLE to EdgeProfile(0.28f, listOf(0x2e6b34, 0x387d3e, 0x245929), "soil"),
        VoxelTileId.HILLS to EdgeProfile(0.36f, listOf(0x7cb342, 0x689f38, 0xd5bc8f), "soil"),
        VoxelTileId.MOUNTAINS to EdgeProfile(0.36f, listOf(0x545b63, 0x4c8c2b, 0x727a84), "soil"),
        VoxelTileId.DESERT to EdgeProfile(0.34f, listOf(0xedd5a7, 0xe2c38d, 0xc87d4b), "sand"),
        VoxelTileId.SWAMP to EdgeProfile(0.26f, listOf(0x4a5d2e, 0x3e6347, 0x4e4431), "swamp", 0.22f),
        VoxelTileId.TUNDRA to EdgeProfile(0.32f, listOf(0x7a8a4b, 0xeef4f8, 0xa64d32), "soil"),
        VoxelTileId.ICE to EdgeProfile(0.38f, listOf(0xeef6fc, 0xb3e5fc, 0x29b6f6), "ice", 0.24f),
        VoxelTileId.COAST to EdgeProfile(0.16f, listOf(0x26c6da, 0x64e5ee, 0xe6cf9e), "sand", 0.16f),
        VoxelTileId.LAKE to EdgeProfile(0.24f, listOf(0x689f38, 0x4e7c29, 0x0288d1), "soil", 0.18f),
        VoxelTileId.OCEAN to EdgeProfile(0.16f, listOf(0x1565c0, 0x1e88e5, 0x0d47a1), "ocean", 0.16f),
        VoxelTileId.CITY to EdgeProfile(0.24f, listOf(0xb5bac0, 0x9ea5ad, 0x78909c), "soil"),
        VoxelTileId.ANCIENT to EdgeProfile(0.24f, listOf(0xe6d3ab, 0xdcc698, 0xc8b084), "sand"),
        VoxelTileId.MEDIEVAL to EdgeProfile(0.24f, listOf(0x558b2f, 0x7b8085, 0x689f38), "soil"),
        VoxelTileId.HOMESTEAD to EdgeProfile(0.25f, listOf(0x7cb342, 0x8bc34a, 0xb89a70), "soil"),
        VoxelTileId.WATERMILL to EdgeProfile(0.25f, listOf(0x7cb342, 0x689f38, 0x95a5a6), "soil"),
        VoxelTileId.REDBARN to EdgeProfile(0.25f, listOf(0x7cb342, 0x5e9e3c, 0xa88a64), "soil")
    )
}
