package com.creuzerm.thermalbanner.icons

import com.creuzerm.thermalbanner.icons.ai.AiResponseParser
import com.creuzerm.thermalbanner.icons.contract.IconPluginContract
import com.creuzerm.thermalbanner.icons.data.IconSearchQueryHelper
import com.creuzerm.thermalbanner.icons.data.IndexedIcon
import com.creuzerm.thermalbanner.icons.data.SeedSearchStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

class IconSearchAndSeedingTddTest {

    private fun icon(
        id: String,
        library: String,
        name: String,
        displayName: String,
        tags: String = "",
        category: String = "General"
    ): IndexedIcon = IndexedIcon(
        iconId = id,
        libraryId = library,
        name = name,
        displayName = displayName,
        category = category,
        tags = tags,
        author = null,
        relPath = "/$name.svg",
        defaultThermalHint = "SOLID",
        baseFetchUrl = "https://example.invalid/$library",
        licenseSpdx = "MIT",
        upstreamRepo = "https://example.invalid/$library"
    )

    @Test
    fun planContextSeed_classifiesSimplePhrasesForRegularSearch() {
        val bday = IconSearchQueryHelper.planContextSeed("HAPPY BIRTHDAY!")
        assertEquals(SeedSearchStrategy.REGULAR_KEYWORD, bday.strategy)
        assertEquals("happy birthday", bday.queryText)

        val single = IconSearchQueryHelper.planContextSeed("dog")
        assertEquals(SeedSearchStrategy.REGULAR_KEYWORD, single.strategy)
        assertEquals("dog", single.queryText)

        val mixedCase = IconSearchQueryHelper.planContextSeed("Garage Sale")
        assertEquals(SeedSearchStrategy.REGULAR_KEYWORD, mixedCase.strategy)
        assertEquals("Garage Sale", mixedCase.queryText)

        val fourWords = IconSearchQueryHelper.planContextSeed("Welcome Home Baby Girl")
        assertEquals(SeedSearchStrategy.REGULAR_KEYWORD, fourWords.strategy)
        assertEquals("Welcome Home Baby Girl", fourWords.queryText)

        val numbered = IconSearchQueryHelper.planContextSeed("Happy 40th Birthday!")
        assertEquals(SeedSearchStrategy.REGULAR_KEYWORD, numbered.strategy)
        assertEquals("Happy 40th Birthday", numbered.queryText)

        for (empty in listOf(null, "", "   \n  ", "!!!", "• -")) {
            val plan = IconSearchQueryHelper.planContextSeed(empty)
            assertEquals(SeedSearchStrategy.NONE, plan.strategy)
            assertEquals("", plan.queryText)
        }
    }

    @Test
    fun planContextSeed_classifiesComplexMultilineBulletsAndLongTextForAi() {
        val twoLine = IconSearchQueryHelper.planContextSeed("Happy Birthday\nAlex")
        assertEquals(SeedSearchStrategy.AI_WHEN_AVAILABLE, twoLine.strategy)
        assertEquals("Happy Birthday; Alex", twoLine.queryText)

        val singleBullet = IconSearchQueryHelper.planContextSeed("• Stay safe")
        assertEquals(SeedSearchStrategy.AI_WHEN_AVAILABLE, singleBullet.strategy)
        assertEquals("Stay safe", singleBullet.queryText)

        val numberedBullet = IconSearchQueryHelper.planContextSeed("1. Keep out")
        assertEquals(SeedSearchStrategy.AI_WHEN_AVAILABLE, numberedBullet.strategy)
        assertEquals("Keep out", numberedBullet.queryText)

        for (punctuated in listOf(
            "Garage Sale (Cash Only)",
            "Ready for the weekend?",
            "Keep out. Authorized only."
        )) {
            assertEquals(
                "Expected AI_WHEN_AVAILABLE for '$punctuated'",
                SeedSearchStrategy.AI_WHEN_AVAILABLE,
                IconSearchQueryHelper.planContextSeed(punctuated).strategy
            )
        }

        val fiveWords = IconSearchQueryHelper.planContextSeed("Welcome to the annual neighborhood barbecue")
        assertEquals(SeedSearchStrategy.AI_WHEN_AVAILABLE, fiveWords.strategy)

        val over40Chars = IconSearchQueryHelper.planContextSeed("GARAGE BIN #04 - Holiday Lights & Extension Cords")
        assertEquals(SeedSearchStrategy.AI_WHEN_AVAILABLE, over40Chars.strategy)

        val bullets = """
            • Don't add to the population (no unplanned pregnancies)
            • Don't subtract from the population (no deaths or losing body parts)
            • Stay out of the hospital, the newspaper, and jail
            • If you do end up in jail, establish dominance quickly (and remember the judge isn't in until Monday)
        """.trimIndent()
        val complexPlan = IconSearchQueryHelper.planContextSeed(bullets)
        assertEquals(SeedSearchStrategy.AI_WHEN_AVAILABLE, complexPlan.strategy)
        assertFalse(complexPlan.queryText.contains("•"))
        assertTrue(complexPlan.queryText.contains("; "))
        assertTrue(complexPlan.queryText.length <= 500)

        val longComplex = "Rule line one\n" + "word ".repeat(140)
        val capped = IconSearchQueryHelper.planContextSeed(longComplex)
        assertEquals(SeedSearchStrategy.AI_WHEN_AVAILABLE, capped.strategy)
        assertEquals(500, capped.queryText.length)
    }

    @Test
    fun extractContentTokens_normalizesAsciiAndCurlyApostrophesAndHandlesAllStopWords() {
        val text = "Don’t panic, isn't it fine? You’re safe, can’t lose; hospital, newspaper, jail, judge, monday!"
        val tokens = IconSearchQueryHelper.extractContentTokens(text)
        assertFalse(tokens.contains("don"))
        assertFalse(tokens.contains("dont"))
        assertFalse(tokens.contains("isn"))
        assertFalse(tokens.contains("isnt"))
        assertFalse(tokens.contains("you"))
        assertFalse(tokens.contains("youre"))
        assertFalse(tokens.contains("can"))
        assertFalse(tokens.contains("cant"))
        assertTrue(tokens.containsAll(listOf("panic", "fine", "safe", "lose", "hospital", "newspaper", "jail", "judge", "monday")))

        val capped = IconSearchQueryHelper.extractContentTokens(text, maxTokens = 4)
        assertEquals(4, capped.size)

        assertEquals(listOf("no"), IconSearchQueryHelper.extractContentTokens("no"))
        assertEquals(listOf("up"), IconSearchQueryHelper.extractContentTokens("up"))
        assertTrue(IconSearchQueryHelper.extractContentTokens("AND OR NOT NEAR").isEmpty())
    }

    @Test
    fun scoreAndRankIcons_enforcesRelevanceHierarchyAndRejectsAllLibraryIdFalsePositives() {
        val libNoise = listOf(
            "no" to icon("noto:0", "noto", "0", "0", tags = "0 general"),
            "ph" to icon("ph:sun", "ph", "sun", "Sun", tags = "weather bright"),
            "md" to icon("mdi:star", "mdi", "star", "Star", tags = "favorite shape"),
            "ga" to icon("game-icons:axe", "game-icons", "axe", "Axe", tags = "weapon wood"),
            "ta" to icon("tabler:bell", "tabler", "bell", "Bell", tags = "ring alert"),
            "lu" to icon("lucide:car", "lucide", "car", "Car", tags = "vehicle drive"),
            "fa" to icon("fa6-solid:pen", "fa6-solid", "pen", "Pen", tags = "write office"),
            "op" to icon("openmoji:cup", "openmoji", "cup", "Cup", tags = "drink coffee")
        )
        for ((queryTok, falsePositive) in libNoise) {
            val ranked = IconSearchQueryHelper.rankIcons(listOf(falsePositive), listOf(queryTok), limit = 10)
            assertTrue("Expected '$queryTok' to reject ${falsePositive.iconId}", ranked.isEmpty())
        }

        val tagOnly = icon("mdi:pill", "mdi", "pill", "Pill", tags = "hospital medical pharmacy")
        val prefix = icon("mdi:hospitality", "mdi", "hospitality", "Hospitality", tags = "hotel")
        val wholeWord = icon("mdi:building-hospital", "mdi", "building-hospital", "Building Hospital", tags = "medical")
        val exact = icon("mdi:hospital", "mdi", "hospital", "Hospital", tags = "medical")

        val ranked = IconSearchQueryHelper.rankIcons(
            listOf(tagOnly, prefix, wholeWord, exact),
            listOf("hospital"),
            limit = 10
        )
        assertEquals(
            listOf("mdi:hospital", "mdi:building-hospital", "mdi:hospitality", "mdi:pill"),
            ranked.map { it.iconId }
        )

        val skull = icon("mdi:skull", "mdi", "skull", "Skull", tags = "death bone")
        assertEquals(
            listOf("mdi:skull"),
            IconSearchQueryHelper.rankIcons(listOf(skull), listOf("skulls"), limit = 5).map { it.iconId }
        )
        assertEquals(
            listOf("mdi:hospital"),
            IconSearchQueryHelper.rankIcons(listOf(exact), listOf("hospitals"), limit = 5).map { it.iconId }
        )

        val oneMatch = icon("mdi:hospital-alt", "mdi", "hospital-alt", "Hospital Alt", tags = "building")
        val twoMatch = icon("mdi:hospital-cross", "mdi", "hospital-cross", "Hospital Cross", tags = "cross medical")
        assertEquals(
            "mdi:hospital-cross",
            IconSearchQueryHelper.rankIcons(listOf(oneMatch, twoMatch), listOf("hospital", "cross"), limit = 5)
                .first().iconId
        )

        val brandMonday = icon("tabler:brand-monday", "tabler", "brand-monday", "Brand Monday", tags = "monday logo")
        val mondayAlert = icon("mdi:monday-alert", "mdi", "monday-alert", "Monday Alert", tags = "monday")
        assertEquals(
            "mdi:monday-alert",
            IconSearchQueryHelper.rankIcons(listOf(brandMonday, mondayAlert), listOf("monday"), limit = 5)
                .first().iconId
        )
        assertTrue(
            IconSearchQueryHelper.scoreIconMatch(brandMonday, listOf("brand")) >
                IconSearchQueryHelper.scoreIconMatch(brandMonday, listOf("monday"))
        )

        assertTrue(IconSearchQueryHelper.rankIcons(emptyList(), listOf("hospital"), limit = 5).isEmpty())
        assertTrue(IconSearchQueryHelper.rankIcons(listOf(exact), listOf("hospital"), limit = 0).isEmpty())
    }

    @Test
    fun interleaveIconGroups_deduplicatesDisplayNamesInPass1AndPreservesVariantsInPass2() {
        val g1 = listOf(
            icon("mdi:hospital", "mdi", "hospital", "Hospital"),
            icon("tabler:hospital", "tabler", "hospital", "Hospital"),
            icon("mdi:ambulance", "mdi", "ambulance", "Ambulance")
        )
        val g2 = listOf(
            icon("mdi:newspaper", "mdi", "newspaper", "Newspaper"),
            icon("tabler:newspaper", "tabler", "newspaper", "Newspaper")
        )
        val g3 = listOf(
            icon("mdi:gavel", "mdi", "gavel", "Gavel"),
            icon("mdi:hospital", "mdi", "hospital", "Hospital")
        )

        val merged = IconSearchQueryHelper.interleaveIconGroups(listOf(emptyList(), g1, g2, g3), limit = 6)
        assertEquals(
            listOf("mdi:hospital", "mdi:newspaper", "mdi:gavel", "mdi:ambulance", "tabler:hospital", "tabler:newspaper"),
            merged.map { it.iconId }
        )
        assertEquals(merged.size, merged.map { it.iconId }.distinct().size)

        assertEquals(
            listOf("mdi:hospital", "mdi:newspaper"),
            IconSearchQueryHelper.interleaveIconGroups(listOf(g1, g2), limit = 2).map { it.iconId }
        )
        assertTrue(IconSearchQueryHelper.interleaveIconGroups(emptyList(), limit = 10).isEmpty())
        assertEquals(
            listOf("mdi:hospital", "mdi:ambulance", "tabler:hospital"),
            IconSearchQueryHelper.interleaveIconGroups(listOf(g1), limit = 3).map { it.iconId }
        )
    }

    @Test
    fun offlineSynonyms_expandMultiDomainTermsAndSupportSourceTokenInclusion() {
        val excluded = IconSearchQueryHelper.findOfflineSynonyms("happy birthday", includeMatchedSourceTokens = false)
        assertFalse(excluded.contains("birthday"))
        assertTrue(excluded.containsAll(listOf("cake", "balloon", "party")))

        val included = IconSearchQueryHelper.findOfflineSynonyms("happy birthday", includeMatchedSourceTokens = true)
        assertTrue(included.containsAll(listOf("birthday", "cake", "balloon", "party")))

        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("pregnancies").containsAll(listOf("baby", "stork")))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("deaths").containsAll(listOf("skull", "coffin")))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("rules").containsAll(listOf("checklist", "warning")))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("cords").containsAll(listOf("plug", "cable")))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("wifi").containsAll(listOf("router", "signal")))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("garage").containsAll(listOf("box", "archive")))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("shipping").containsAll(listOf("truck", "package")))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("hospital").containsAll(listOf("ambulance", "bandage")))
    }

    @Test
    fun aiThemePromptAndParser_enforceBudgetSanitizeDelimitersAndHandleMalformedInputs() {
        val hugeTheme = "\"\"\"Line 1\"\"\"\n" + "alert ".repeat(200)
        val prompt = AiResponseParser.buildThemeSearchPrompt(hugeTheme)
        assertFalse(prompt.contains("\"\"\""))
        assertTrue(prompt.length < 1800)
        assertTrue(prompt.contains("STRICT JSON"))

        val fenced = """
            Sure, here are keywords:
            ```json
            {"keywords": ["checklist", "no", "not", "police-car", "The", "gavel", "dont", "stay", "remember", "monday", "hospital", "ambulance", "crown", "skull", "baby", "siren", "warning", "extra"]}
            ```
        """.trimIndent()
        val parsed = AiResponseParser.parseThemeExpansionJson(fenced)
        assertEquals(
            listOf("checklist", "police", "car", "gavel", "monday", "hospital", "ambulance", "crown", "skull", "baby"),
            parsed
        )
        assertEquals(10, parsed.size)

        assertTrue(AiResponseParser.parseThemeExpansionJson("not json").isEmpty())
        assertTrue(AiResponseParser.parseThemeExpansionJson("""{"keywords": []}""").isEmpty())
        assertEquals("com.creuzerm.thermalbanner.extra.CONTEXT_TEXT", IconPluginContract.EXTRA_CONTEXT_TEXT)
    }

    @Test
    fun bundledIconIndexAsset_isValidGzippedSqliteDatabase() {
        val assetFile = listOf(
            File("src/main/assets/icons_index.db.z"),
            File("app/src/main/assets/icons_index.db.z")
        ).firstOrNull { it.exists() }
        assertTrue("Expected bundled icons_index.db.z asset to exist", assetFile != null && assetFile.length() > 100_000L)

        val headerBytes = ByteArray(16)
        GZIPInputStream(assetFile!!.inputStream().buffered()).use { gz ->
            var readTotal = 0
            while (readTotal < headerBytes.size) {
                val n = gz.read(headerBytes, readTotal, headerBytes.size - readTotal)
                if (n <= 0) break
                readTotal += n
            }
            assertEquals(16, readTotal)
        }
        assertEquals("SQLite format 3\u0000", String(headerBytes, Charsets.US_ASCII))
    }
}
