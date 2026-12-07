package com.originos.multitimerwidget

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object ClashOfClansParser {

    data class ParseResult(
        val playerTag: String,
        val timers: List<TimerItem>,
        val skippedExpiredCount: Int
    )

    fun parseVillageJson(rawJson: String): ParseResult {
        val trimmed = rawJson.trim()
        val startIdx = trimmed.indexOf('{')
        val endIdx = trimmed.lastIndexOf('}')
        if (startIdx == -1 || endIdx <= startIdx) {
            throw IllegalArgumentException("No valid JSON object found. Copy the village export from Clash of Clans first.")
        }

        val root = JSONObject(trimmed.substring(startIdx, endIdx + 1))
        val tag = root.optString("tag", "Village")

        // CoC JSON includes "timestamp" in epoch seconds (or ms). Subtract elapsed time since export!
        val nowMillis = System.currentTimeMillis()
        var exportTimeMillis = nowMillis
        if (root.has("timestamp")) {
            val rawTs = root.optLong("timestamp", 0L)
            if (rawTs > 0L) {
                exportTimeMillis = if (rawTs < 10_000_000_000L) rawTs * 1000L else rawTs
            }
        }

        val sections = listOf(
            "buildings" to false,
            "traps" to false,
            "units" to false,
            "siege_machines" to false,
            "heroes" to false,
            "spells" to false,
            "pets" to false,
            "equipment" to false,
            "helpers" to false,
            "buildings2" to true,
            "traps2" to true,
            "units2" to true,
            "heroes2" to true
        )

        val result = mutableListOf<TimerItem>()
        var skippedExpired = 0

        for ((key, isBuilderBase) in sections) {
            val arr: JSONArray = root.optJSONArray(key) ?: continue
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val timerSec = obj.optLong("timer", 0L)
                if (timerSec <= 0L) continue

                val endMillis = exportTimeMillis + (timerSec * 1000L)
                if (endMillis <= nowMillis) {
                    skippedExpired++
                    continue
                }

                val dataId = obj.optInt("data", -1)
                val currentLvl = obj.optInt("lvl", -1)
                val baseName = resolveName(dataId, key)
                val prefix = if (isBuilderBase && !baseName.startsWith("Battle ")) "[BB] " else ""
                val lvlSuffix = if (currentLvl >= 0) " → Lv ${currentLvl + 1}" else ""

                result.add(
                    TimerItem(
                        id = UUID.randomUUID().toString(),
                        label = "$prefix$baseName$lvlSuffix",
                        endTimeMillis = endMillis,
                        notified = false,
                        source = "coc"
                    )
                )
            }
        }

        return ParseResult(
            playerTag = tag,
            timers = result.sortedBy { it.endTimeMillis },
            skippedExpiredCount = skippedExpired
        )
    }

    private fun resolveName(id: Int, sectionKey: String): String {
        return ID_MAP[id] ?: when (sectionKey) {
            "buildings", "buildings2" -> "Building ($id)"
            "traps", "traps2" -> "Trap ($id)"
            "units", "units2", "siege_machines" -> "Troop ($id)"
            "spells" -> "Spell ($id)"
            "heroes", "heroes2" -> "Hero ($id)"
            "pets" -> "Pet ($id)"
            "equipment" -> "Equipment ($id)"
            "helpers" -> "Helper ($id)"
            else -> "Upgrade ($id)"
        }
    }

    private val ID_MAP: Map<Int, String> = mapOf(
        // Home Village Buildings
        1000000 to "Army Camp",
        1000001 to "Town Hall",
        1000002 to "Elixir Collector",
        1000003 to "Elixir Storage",
        1000004 to "Gold Mine",
        1000005 to "Gold Storage",
        1000006 to "Barracks",
        1000007 to "Laboratory",
        1000008 to "Cannon",
        1000009 to "Archer Tower",
        1000010 to "Wall",
        1000011 to "Wizard Tower",
        1000012 to "Air Defense",
        1000013 to "Mortar",
        1000014 to "Clan Castle",
        1000015 to "Builder's Hut",
        1000019 to "Hidden Tesla",
        1000020 to "Spell Factory",
        1000021 to "X-Bow",
        1000023 to "Dark Elixir Drill",
        1000024 to "Dark Elixir Storage",
        1000026 to "Dark Barracks",
        1000027 to "Inferno Tower",
        1000028 to "Air Sweeper",
        1000029 to "Dark Spell Factory",
        1000031 to "Eagle Artillery",
        1000032 to "Bomb Tower",
        1000059 to "Workshop",
        1000064 to "B.O.B's Hut",
        1000067 to "Scattershot",
        1000068 to "Pet House",
        1000070 to "Blacksmith",
        1000071 to "Hero Hall",
        1000072 to "Spell Tower",
        1000077 to "Monolith",
        1000079 to "Multi-Gear Tower",
        1000084 to "Multi-Archer Tower",
        1000085 to "Ricochet Cannon",
        1000086 to "Revenge Tower",
        1000089 to "Firespitter",
        1000093 to "Helper Hut",
        1000097 to "Crafting Station",

        // Builder Base Buildings
        1000033 to "Builder Barracks",
        1000034 to "Builder Hall",
        1000035 to "BB Gold Mine",
        1000036 to "BB Gold Storage",
        1000037 to "BB Elixir Collector",
        1000038 to "BB Elixir Storage",
        1000039 to "Clock Tower",
        1000040 to "Gem Mine",
        1000041 to "Double Cannon",
        1000042 to "BB Archer Tower",
        1000043 to "Firecrackers",
        1000044 to "Crusher",
        1000045 to "Guard Post",
        1000046 to "Star Laboratory",
        1000047 to "Spring Trap",
        1000048 to "Push Trap",
        1000050 to "BB Hidden Tesla",
        1000051 to "Roaster",
        1000052 to "Air Bombs",
        1000053 to "Giant Cannon",
        1000054 to "Multi Mortar",
        1000055 to "Mega Tesla",
        1000056 to "Lava Launcher",
        1000058 to "B.O.B Control",
        1000063 to "Reinforcement Camp",
        1000065 to "Healing Hut",
        1000078 to "X-Bow (BB)",
        1000080 to "O.T.T.O's Outpost",

        // Traps
        12000000 to "Bomb",
        12000001 to "Spring Trap",
        12000002 to "Giant Bomb",
        12000005 to "Air Bomb",
        12000006 to "Seeking Air Mine",
        12000008 to "Skeleton Trap",
        12000016 to "Tornado Trap",
        12000020 to "Giga Bomb",

        // Heroes
        28000000 to "Barbarian King",
        28000001 to "Archer Queen",
        28000002 to "Grand Warden",
        28000003 to "Battle Machine",
        28000004 to "Royal Champion",
        28000005 to "Battle Copter",
        28000006 to "Minion Prince",

        // Pets
        73000000 to "L.A.S.S.I",
        73000001 to "Electro Owl",
        73000002 to "Mighty Yak",
        73000003 to "Unicorn",
        73000004 to "Frosty",
        73000007 to "Diggy",
        73000008 to "Poison Lizard",
        73000009 to "Phoenix",
        73000010 to "Spirit Fox",
        73000011 to "Angry Jelly",
        73000016 to "Sneezy",

        // Home Village Troops & Siege Machines
        4000000 to "Barbarian",
        4000001 to "Archer",
        4000002 to "Goblin",
        4000003 to "Giant",
        4000004 to "Wall Breaker",
        4000005 to "Balloon",
        4000006 to "Wizard",
        4000007 to "Healer",
        4000008 to "Dragon",
        4000009 to "P.E.K.K.A",
        4000010 to "Minion",
        4000011 to "Hog Rider",
        4000012 to "Valkyrie",
        4000013 to "Golem",
        4000015 to "Witch",
        4000017 to "Lava Hound",
        4000022 to "Bowler",
        4000023 to "Baby Dragon",
        4000024 to "Miner",
        4000051 to "Wall Wrecker",
        4000052 to "Battle Blimp",
        4000053 to "Yeti",
        4000058 to "Ice Golem",
        4000059 to "Electro Dragon",
        4000062 to "Stone Slammer",
        4000065 to "Dragon Rider",
        4000075 to "Siege Barracks",
        4000082 to "Headhunter",
        4000087 to "Log Launcher",
        4000091 to "Flame Flinger",
        4000095 to "Electro Titan",
        4000097 to "Apprentice Warden",
        4000110 to "Root Rider",
        4000123 to "Druid",
        4000132 to "Thrower",
        4000135 to "Battle Drill",
        4000150 to "Furnace",

        // Builder Base Troops
        4000031 to "Raged Barbarian",
        4000032 to "Sneaky Archer",
        4000033 to "Beta Minion",
        4000034 to "Boxer Giant",
        4000035 to "Bomber",
        4000036 to "Power P.E.K.K.A",
        4000037 to "Cannon Cart",
        4000038 to "Drop Ship",
        4000041 to "Baby Dragon (BB)",
        4000042 to "Night Witch",
        4000070 to "Hog Glider",
        4000106 to "Electrofire Wizard",

        // Spells
        26000000 to "Lightning Spell",
        26000001 to "Healing Spell",
        26000002 to "Rage Spell",
        26000003 to "Jump Spell",
        26000005 to "Freeze Spell",
        26000009 to "Poison Spell",
        26000010 to "Earthquake Spell",
        26000011 to "Haste Spell",
        26000016 to "Clone Spell",
        26000017 to "Skeleton Spell",
        26000028 to "Bat Spell",
        26000035 to "Invisibility Spell",
        26000053 to "Recall Spell",
        26000070 to "Overgrowth Spell",
        26000098 to "Revive Spell"
    )
}
