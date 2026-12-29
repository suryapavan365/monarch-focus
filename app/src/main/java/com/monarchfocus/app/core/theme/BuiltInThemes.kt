package com.monarchfocus.app.core.theme

/**
 * Built-in original Play-Store-safe visual themes and lookup helper.
 */
object BuiltInThemes {
    const val DEFAULT_THEME_ID = "shadow_monarch"

    val SHADOW_MONARCH = ThemeSpec(
        id = "shadow_monarch",
        name = "Shadow Monarch",
        subtitle = "Electric blue system interface on deep obsidian OLED.",
        vibeTag = "System Hunter",
        bgHex = "#07090F",
        surfaceHex = "#0F1420",
        surfaceElevatedHex = "#151C2C",
        primaryHex = "#38BDF8",
        secondaryHex = "#7C3AED",
        accentHex = "#22D3EE",
        textPrimaryHex = "#F1F5F9",
        textMutedHex = "#94A3B8",
        rankTitles = listOf(
            "E-Rank",
            "D-Rank",
            "C-Rank",
            "B-Rank",
            "A-Rank",
            "S-Rank",
            "Shadow Monarch"
        ),
        quotes = listOf(
            "Daily quest active: protect this hour until the gate clears.",
            "Silence the noise. Raise your focus beyond your previous rank.",
            "Every unbroken session sharpens your edge for the next trial.",
            "True sovereignty begins the moment you refuse distraction."
        ),
        isRemote = false
    )

    val SHINOBI_EMBER = ThemeSpec(
        id = "shinobi_ember",
        name = "Shinobi Ember",
        subtitle = "Warm volcanic ember glow forged for relentless discipline.",
        vibeTag = "Ember Discipline",
        bgHex = "#0D0907",
        surfaceHex = "#19120E",
        surfaceElevatedHex = "#241913",
        primaryHex = "#FF6B1A",
        secondaryHex = "#FBBF24",
        accentHex = "#FB923C",
        textPrimaryHex = "#FEF3C7",
        textMutedHex = "#C2A88A",
        rankTitles = listOf(
            "Academy",
            "Genin",
            "Chunin",
            "Jonin",
            "ANBU",
            "Sage",
            "Kage"
        ),
        quotes = listOf(
            "Channel every spark of willpower into the single task ahead.",
            "Mastery is forged through steady, unbroken training cycles.",
            "Hold the seal firm until the ember cools into finished work.",
            "Walk the quiet path of discipline and let your output speak."
        ),
        isRemote = false
    )

    val CURSED_VIOLET = ThemeSpec(
        id = "cursed_violet",
        name = "Cursed Violet",
        subtitle = "Ultraviolet and crimson barrier styling for deep concentration.",
        vibeTag = "Domain Focus",
        bgHex = "#080510",
        surfaceHex = "#130D22",
        surfaceElevatedHex = "#1D1433",
        primaryHex = "#A855F7",
        secondaryHex = "#EF4444",
        accentHex = "#C084FC",
        textPrimaryHex = "#F3E8FF",
        textMutedHex = "#A78BFA",
        rankTitles = listOf(
            "Grade 4",
            "Grade 3",
            "Grade 2",
            "Grade 1",
            "Semi-Special",
            "Special Grade",
            "Domain Master"
        ),
        quotes = listOf(
            "Expand your focus domain; leave distraction outside the barrier.",
            "Precision under pressure turns restless energy into calm output.",
            "Seal the perimeter. Nothing enters until the clock strikes zero.",
            "One sharp intention outweighs a hundred scattered impulses."
        ),
        isRemote = false
    )

    val BREATH_OF_DAWN = ThemeSpec(
        id = "breath_of_dawn",
        name = "Breath of Dawn",
        subtitle = "Flowing Discipline",
        vibeTag = "Aqua · Crimson Ink",
        bgHex = "#050D0D",
        surfaceHex = "#0B1A1A",
        surfaceElevatedHex = "#122726",
        primaryHex = "#14B8A6",
        secondaryHex = "#F43F5E",
        accentHex = "#5EEAD4",
        textPrimaryHex = "#ECFEFF",
        textMutedHex = "#7DD3C7",
        rankTitles = listOf(
            "Novice",
            "Mizunoto",
            "Kanoe",
            "Hinoe",
            "Kinoe",
            "Pillar",
            "Dawn Sovereign"
        ),
        quotes = listOf(
            "Steady your breath and let calm momentum carry the hour.",
            "Every clear stroke begins with a quiet, undivided mind.",
            "Hold form under pressure until the final second fades.",
            "Flow past distraction without breaking your rhythm."
        ),
        isRemote = false
    )

    val TITAN_EMERALD = ThemeSpec(
        id = "titan_emerald",
        name = "Titan Emerald",
        subtitle = "Scout Regiment",
        vibeTag = "Emerald · Steel Gold",
        bgHex = "#080C0A",
        surfaceHex = "#101914",
        surfaceElevatedHex = "#18261E",
        primaryHex = "#10B981",
        secondaryHex = "#D4AF37",
        accentHex = "#34D399",
        textPrimaryHex = "#ECFDF5",
        textMutedHex = "#86EFAC",
        rankTitles = listOf(
            "Cadet",
            "Recruit",
            "Scout",
            "Veteran",
            "Squad Lead",
            "Captain",
            "Commander"
        ),
        quotes = listOf(
            "Hold the perimeter and protect your finest hours.",
            "Push past hesitation; clarity waits beyond the wall.",
            "Disciplined effort turns hard ground into conquered territory.",
            "Stand firm in the present block until the mission clears."
        ),
        isRemote = false
    )

    val SOLAR_HORIZON = ThemeSpec(
        id = "solar_horizon",
        name = "Solar Horizon",
        subtitle = "Sunset Frontier",
        vibeTag = "Amber · Ocean Cobalt",
        bgHex = "#090B14",
        surfaceHex = "#111626",
        surfaceElevatedHex = "#1B233D",
        primaryHex = "#F59E0B",
        secondaryHex = "#3B82F6",
        accentHex = "#FCD34D",
        textPrimaryHex = "#FFFBEB",
        textMutedHex = "#93C5FD",
        rankTitles = listOf(
            "Rookie",
            "Wanderer",
            "Striker",
            "Vanguard",
            "Ace",
            "Legend",
            "Solar King"
        ),
        quotes = listOf(
            "Set the course boldly and sail straight through distraction.",
            "Momentum rises when you commit fully to one horizon.",
            "Outwork yesterday's drift with one bright, unbroken block.",
            "Keep your eyes forward until the bell marks the shore."
        ),
        isRemote = false
    )

    val MINIMAL_OLED = ThemeSpec(
        id = "minimal_oled",
        name = "Minimal OLED",
        subtitle = "Pure true-black monochrome crafted for zero distraction.",
        vibeTag = "Pure Minimal",
        bgHex = "#000000",
        surfaceHex = "#0D0D0F",
        surfaceElevatedHex = "#18181B",
        primaryHex = "#E5E7EB",
        secondaryHex = "#64748B",
        accentHex = "#FFFFFF",
        textPrimaryHex = "#FFFFFF",
        textMutedHex = "#9CA3AF",
        rankTitles = listOf(
            "Tier 1",
            "Tier 2",
            "Tier 3",
            "Tier 4",
            "Tier 5",
            "Tier 6",
            "Apex"
        ),
        quotes = listOf(
            "Remove everything unnecessary. Finish what matters.",
            "Depth requires quiet time without interruption.",
            "Stay present with one clear task until completion.",
            "Consistency builds what urgency cannot."
        ),
        isRemote = false
    )

    val ALL: List<ThemeSpec> = listOf(
        SHADOW_MONARCH,
        SHINOBI_EMBER,
        CURSED_VIOLET,
        BREATH_OF_DAWN,
        TITAN_EMERALD,
        SOLAR_HORIZON,
        MINIMAL_OLED
    )

    /**
     * Resolves a theme by [id], preferring built-in themes before [extraThemes],
     * and falling back to [SHADOW_MONARCH] if no match exists.
     */
    fun byId(id: String, extraThemes: List<ThemeSpec> = emptyList()): ThemeSpec {
        return ALL.firstOrNull { it.id == id }
            ?: extraThemes.firstOrNull { it.id == id }
            ?: SHADOW_MONARCH
    }
}
