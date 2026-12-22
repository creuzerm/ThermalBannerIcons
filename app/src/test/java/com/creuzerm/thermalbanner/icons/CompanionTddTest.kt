package com.creuzerm.thermalbanner.icons

import com.creuzerm.thermalbanner.icons.ai.AiModelRegistry
import com.creuzerm.thermalbanner.icons.ai.AiResponseParser
import com.creuzerm.thermalbanner.icons.ai.IconReviewRequest
import com.creuzerm.thermalbanner.icons.ai.LanVisionConfig
import com.creuzerm.thermalbanner.icons.ai.ModelDownloadManager
import com.creuzerm.thermalbanner.icons.contract.IconPluginContract
import com.creuzerm.thermalbanner.icons.data.IconSearchQueryHelper
import com.creuzerm.thermalbanner.icons.data.IndexedIcon
import com.creuzerm.thermalbanner.icons.data.SeedSearchStrategy
import com.creuzerm.thermalbanner.icons.svg.CompanionSvgSanitizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CompanionTddTest {

    @Test
    fun safeFtsQuery_sanitizesPunctuationQuotesAndReservedOperators() {
        assertEquals("", IconSearchQueryHelper.buildSafeFtsQuery("   "))
        assertEquals("", IconSearchQueryHelper.buildSafeFtsQuery("!@#\$%^&*()"))
        assertEquals("crown* royal*", IconSearchQueryHelper.buildSafeFtsQuery("crown \"royal\" AND NOT OR"))
        assertEquals("birthday* cake* party*", IconSearchQueryHelper.buildSafeFtsQuery("birthday-cake: party!"))
    }

    @Test
    fun companionSvgSanitizer_normalizesCurrentColorAnd1emDimensions() {
        val iconifySvg = """
            <svg xmlns="http://www.w3.org/2000/svg" width="1em" height="1em" viewBox="0 0 24 24">
                <path fill="none" stroke="currentColor" stroke-width="2" d="M12 2L15 8H9Z"/>
            </svg>
        """.trimIndent()
        val res = CompanionSvgSanitizer.sanitize(iconifySvg)
        assertFalse(res.sanitizedSvg.contains("currentColor"))
        assertTrue(res.sanitizedSvg.contains("""stroke="#000000""""))
        assertFalse(res.sanitizedSvg.contains("""width="1em""""))
        assertTrue(res.sanitizedSvg.contains("""viewBox="0 0 24 24""""))
        assertFalse(res.hasThinStrokeWarning)
    }

    @Test
    fun companionSvgSanitizer_detectsThinStrokesAndStripsGameIconsBg() {
        val raw = """
            <svg viewBox="0 0 512 512">
                <path d="M0 0h512v512H0z" fill="#000"/>
                <path d="M50 50h100v100H50z" fill="#fff" stroke="#fff" stroke-width="0.4"/>
            </svg>
        """.trimIndent()
        val res = CompanionSvgSanitizer.sanitize(raw)
        assertTrue(res.strippedDarkBackground)
        assertTrue(res.hasThinStrokeWarning)
        assertFalse(res.sanitizedSvg.contains("M0 0h512v512H0z"))
        assertTrue(res.sanitizedSvg.contains("#000000"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun companionSvgSanitizer_rejectsDoctypeEntity() {
        CompanionSvgSanitizer.sanitize("""<!DOCTYPE svg><svg viewBox="0 0 10 10"><path d="M0 0"/></svg>""")
    }

    @Test
    fun companionSvgSanitizer_stripsScriptAndForeignObject() {
        val raw = """<svg viewBox="0 0 24 24" onload="x()"><script>bad()</script><foreignObject/><path d="M0 0h10v10z"/></svg>"""
        val res = CompanionSvgSanitizer.sanitize(raw)
        assertFalse(res.sanitizedSvg.contains("script"))
        assertFalse(res.sanitizedSvg.contains("foreignObject"))
        assertFalse(res.sanitizedSvg.contains("onload"))
        assertTrue(res.strippedElementCount >= 2)
        assertTrue(res.strippedAttributeCount >= 1)
    }

    @Test
    fun zipSlipGuard_allowsInsideDestAndBlocksTraversal() {
        val sep = File.separator
        val base = "${sep}data${sep}user${sep}0${sep}pkg${sep}files${sep}svg_cache"
        assertTrue(CompanionSvgSanitizer.validateZipEntryPath(base, "$base${sep}pack_abc.svg"))
        assertFalse(CompanionSvgSanitizer.validateZipEntryPath(base, "${sep}data${sep}user${sep}0${sep}pkg${sep}evil.svg"))
    }

    @Test
    fun aiConfigDefaults_haveZeroPiiAndValidHttpsPresets() {
        val lan = LanVisionConfig()
        assertFalse(lan.enabled)
        assertEquals("", lan.baseUrl)
        assertEquals("", lan.modelName)
        assertEquals("", lan.apiKey)

        val gemmaE2b = AiModelRegistry.PRESETS.first { it.id == "gemma4-e2b" }
        assertTrue(gemmaE2b.minExpectedBytes in 2_000_000_000L..2_481_831_936L)
        for (preset in AiModelRegistry.PRESETS) {
            assertTrue(preset.downloadUrl.startsWith("https://"))
            assertTrue(preset.fileName.endsWith(".litertlm"))
            assertFalse(preset.downloadUrl.contains("192.168."))
        }
        assertEquals("com.creuzerm.thermalbanner.ACTION_PICK_ICON", IconPluginContract.ACTION_PICK_ICON)
    }

    @Test
    fun aiResponseParser_handlesFencedJsonAndMalformedFallback() {
        val fenced = """
            Here is the inspection:
            ```json
            {
              "thermal_score": 92,
              "matches_concept": true,
              "safety_flag": "OK",
              "issues": ["dense_solid_fill"],
              "recommended_style": "OUTLINE",
              "recommended_invert": false,
              "recommended_min_width_inches": 1.5,
              "generated_tags": ["Crown", "Royal", "King"],
              "summary": "Crisp crown silhouette suitable for thermal banners."
            }
            ```
        """.trimIndent()
        val parsed = AiResponseParser.parseAiReviewJson(fenced)
        assertEquals(92, parsed.thermalScore)
        assertTrue(parsed.matchesConcept)
        assertEquals("OK", parsed.safetyFlag)
        assertEquals("OUTLINE", parsed.recommendedStyle)
        assertEquals(listOf("crown", "royal", "king"), parsed.generatedTags)

        val fallback = AiResponseParser.parseAiReviewJson("not valid json at all")
        assertEquals("SOLID", fallback.recommendedStyle)
        assertEquals("OK", fallback.safetyFlag)

        val themeKeywords = AiResponseParser.parseThemeExpansionJson("""{"keywords": ["Rocket", "Planet", "Star", "a"]}""")
        assertEquals(listOf("rocket", "planet", "star"), themeKeywords)
    }

    @Test
    fun iconReviewPrompt_omitsRawSvgWhenVisionAttachedAndCapsTextFallback() {
        val longSvg = "<svg viewBox=\"0 0 24 24\"><path d=\"" + ("M0 0h10v10".repeat(80)) + "\"/></svg>"
        val visionReq = IconReviewRequest(
            iconId = "lucide:rocket",
            displayName = "Rocket",
            sourceLibrary = "lucide",
            tags = "space rocket",
            sanitizedSvg = longSvg,
            previewPngBytes = byteArrayOf(1, 2, 3)
        )
        val visionPrompt = AiResponseParser.buildIconReviewPrompt(visionReq, includeSvgSnippet = false)
        assertFalse(visionPrompt.contains("SVG Snippet:"))
        assertTrue(visionPrompt.contains("SVG Bytes: ${longSvg.length}"))

        val textPrompt = AiResponseParser.buildIconReviewPrompt(visionReq, includeSvgSnippet = true)
        assertTrue(textPrompt.contains("SVG Snippet: ${longSvg.take(400)}"))
        assertFalse(textPrompt.contains(longSvg.take(420)))
    }

    @Test
    fun indexedIcon_fetchUrlNormalizesTrailingAndLeadingSlashes() {
        val icon = IndexedIcon(
            iconId = "mdi:crown",
            libraryId = "mdi",
            name = "crown",
            displayName = "Crown",
            category = "General",
            tags = "crown",
            author = "Pictogrammers",
            relPath = "/crown.svg",
            defaultThermalHint = "SOLID",
            baseFetchUrl = "https://api.iconify.design/mdi/",
            licenseSpdx = "Apache-2.0",
            upstreamRepo = "https://github.com/Templarian/MaterialDesign"
        )
        assertEquals("https://api.iconify.design/mdi/crown.svg", icon.fetchUrl)
    }

    @Test
    fun stemToken_normalizesRegularAndIrregularPlurals() {
        assertEquals("dog", IconSearchQueryHelper.stemToken("dogs"))
        assertEquals("cat", IconSearchQueryHelper.stemToken("cats"))
        assertEquals("puppy", IconSearchQueryHelper.stemToken("puppies"))
        assertEquals("party", IconSearchQueryHelper.stemToken("parties"))
        assertEquals("box", IconSearchQueryHelper.stemToken("boxes"))
        assertEquals("glass", IconSearchQueryHelper.stemToken("glasses"))
        assertEquals("boss", IconSearchQueryHelper.stemToken("boss"))
        assertEquals("bus", IconSearchQueryHelper.stemToken("bus"))
        assertEquals("king", IconSearchQueryHelper.stemToken("king"))
    }

    @Test
    fun offlineSynonyms_expandEverydayTermsWithoutAi() {
        val puppySynonyms = IconSearchQueryHelper.findOfflineSynonyms("puppy")
        assertTrue(puppySynonyms.contains("dog"))
        assertTrue(puppySynonyms.contains("paw"))

        val puppiesSynonyms = IconSearchQueryHelper.findOfflineSynonyms("puppies")
        assertTrue(puppiesSynonyms.contains("dog"))

        val kittySynonyms = IconSearchQueryHelper.findOfflineSynonyms("kitty")
        assertTrue(kittySynonyms.contains("cat"))

        val xmasSynonyms = IconSearchQueryHelper.findOfflineSynonyms("xmas")
        assertTrue(xmasSynonyms.contains("christmas"))
    }

    @Test
    fun orFtsQuery_buildsUppercaseSafeOrExpression() {
        assertEquals(
            "dog* OR paw*",
            IconSearchQueryHelper.buildOrFtsQuery(listOf("dog", "paw", "AND", "a"))
        )
    }

    @Test
    fun modelDownloadManager_parsesContentRangeTotalsFor416And206() {
        assertEquals(
            2_481_831_936L,
            ModelDownloadManager.parseContentRangeTotal("bytes */2481831936")
        )
        assertEquals(
            500L,
            ModelDownloadManager.parseContentRangeTotal("bytes 0-10/500")
        )
        assertEquals(null, ModelDownloadManager.parseContentRangeTotal("bytes */*"))
        assertEquals(null, ModelDownloadManager.parseContentRangeTotal(null))
    }

    private fun testIcon(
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
    fun planContextSeed_routesSimpleToRegularAndComplexToAi() {
        val simple = IconSearchQueryHelper.planContextSeed("HAPPY BIRTHDAY!")
        assertEquals(SeedSearchStrategy.REGULAR_KEYWORD, simple.strategy)
        assertEquals("happy birthday", simple.queryText)

        val garageSale = IconSearchQueryHelper.planContextSeed("Garage Sale")
        assertEquals(SeedSearchStrategy.REGULAR_KEYWORD, garageSale.strategy)
        assertEquals("Garage Sale", garageSale.queryText)

        assertEquals(SeedSearchStrategy.NONE, IconSearchQueryHelper.planContextSeed("   \n ! ").strategy)

        val labelBin = IconSearchQueryHelper.planContextSeed("GARAGE BIN #04 - Holiday Lights & Extension Cords")
        assertEquals(SeedSearchStrategy.AI_WHEN_AVAILABLE, labelBin.strategy)

        val bullets = """
            • Don't add to the population (no unplanned pregnancies)
            • Don't subtract from the population (no deaths or losing body parts)
            • Stay out of the hospital, the newspaper, and jail
            • If you do end up in jail, establish dominance quickly (and remember the judge isn't in until Monday)
        """.trimIndent()
        val complex = IconSearchQueryHelper.planContextSeed(bullets)
        assertEquals(SeedSearchStrategy.AI_WHEN_AVAILABLE, complex.strategy)
        assertFalse(complex.queryText.contains("•"))
        assertTrue(complex.queryText.contains("hospital, the newspaper, and jail"))
    }

    @Test
    fun extractContentTokens_removesContractionsAndStopWordsWithoutTruncatingEndNouns() {
        val bullets = """
            • Don't add to the population (no unplanned pregnancies)
            • Don't subtract from the population (no deaths or losing body parts)
            • Stay out of the hospital, the newspaper, and jail
            • If you do end up in jail, establish dominance quickly (and remember the judge isn't in until Monday)
        """.trimIndent()
        val tokens = IconSearchQueryHelper.extractContentTokens(bullets)
        assertFalse(tokens.contains("don"))
        assertFalse(tokens.contains("dont"))
        assertFalse(tokens.contains("to"))
        assertFalse(tokens.contains("the"))
        assertFalse(tokens.contains("no"))
        assertFalse(tokens.contains("isn"))
        assertFalse(tokens.contains("isnt"))
        assertFalse(tokens.contains("until"))
        assertTrue(tokens.containsAll(listOf("pregnancies", "deaths", "hospital", "newspaper", "jail", "dominance", "judge", "monday")))

        assertEquals(listOf("no"), IconSearchQueryHelper.extractContentTokens("no"))
    }

    @Test
    fun rankIcons_rejectsLibraryIdNoiseAndPenalizesBrands() {
        val notoZero = testIcon("noto:0", "noto", "0", "0", tags = "0 general")
        val noSmoking = testIcon("tabler:smoking-no", "tabler", "smoking-no", "Smoking No", tags = "no smoking ban")
        val rankedNo = IconSearchQueryHelper.rankIcons(listOf(notoZero, noSmoking), listOf("no"), limit = 10)
        assertEquals(listOf("tabler:smoking-no"), rankedNo.map { it.iconId })

        val pillTagMatch = testIcon("mdi:pill", "mdi", "pill", "Pill", tags = "hospital medical pharmacy")
        val hospitalExact = testIcon("mdi:hospital", "mdi", "hospital", "Hospital", tags = "building medical")
        val rankedHosp = IconSearchQueryHelper.rankIcons(listOf(pillTagMatch, hospitalExact), listOf("hospital"), limit = 10)
        assertEquals("mdi:hospital", rankedHosp.first().iconId)

        val brandMonday = testIcon("tabler:brand-monday", "tabler", "brand-monday", "Brand Monday", tags = "monday logo")
        val mondaySchedule = testIcon("mdi:monday-alert", "mdi", "monday-alert", "Monday Alert", tags = "monday")
        val rankedMon = IconSearchQueryHelper.rankIcons(listOf(brandMonday, mondaySchedule), listOf("monday"), limit = 10)
        assertEquals("mdi:monday-alert", rankedMon.first().iconId)
    }

    @Test
    fun interleaveIconGroups_diversifiesTopResultsAcrossConcepts() {
        val g1 = listOf(
            testIcon("mdi:hospital", "mdi", "hospital", "Hospital"),
            testIcon("tabler:hospital", "tabler", "hospital", "Hospital"),
            testIcon("mdi:ambulance", "mdi", "ambulance", "Ambulance")
        )
        val g2 = listOf(
            testIcon("mdi:newspaper", "mdi", "newspaper", "Newspaper"),
            testIcon("tabler:newspaper", "tabler", "newspaper", "Newspaper")
        )
        val g3 = listOf(
            testIcon("mdi:gavel", "mdi", "gavel", "Gavel")
        )
        val merged = IconSearchQueryHelper.interleaveIconGroups(listOf(g1, g2, g3), limit = 6)
        assertEquals(
            listOf("mdi:hospital", "mdi:newspaper", "mdi:gavel", "mdi:ambulance", "tabler:hospital", "tabler:newspaper"),
            merged.map { it.iconId }
        )
    }

    @Test
    fun offlineSynonyms_expandCelebrationAndRulesConcepts() {
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("birthday").containsAll(listOf("cake", "balloon", "party")))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("jail").containsAll(listOf("prison", "handcuffs", "police")))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("judge").contains("gavel"))
        assertTrue(IconSearchQueryHelper.findOfflineSynonyms("deaths").contains("skull"))
    }

    @Test
    fun themeSearchPromptAndParser_guideConcreteNounsAndFilterStopWords() {
        val prompt = AiResponseParser.buildThemeSearchPrompt("Stay out of jail; remember the judge isn't in until Monday")
        assertTrue(prompt.contains("concrete"))
        assertTrue(prompt.contains("STRICT JSON"))
        assertTrue(prompt.contains("Stay out of jail"))

        val parsed = AiResponseParser.parseThemeExpansionJson(
            """{"keywords": ["warning", "no", "police car", "the", "gavel", "hospital", "stay", "handcuffs"]}"""
        )
        assertEquals(listOf("warning", "police", "car", "gavel", "hospital", "handcuffs"), parsed)
        assertEquals("com.creuzerm.thermalbanner.extra.CONTEXT_TEXT", IconPluginContract.EXTRA_CONTEXT_TEXT)
    }
}
