package com.creuzerm.thermalbanner.icons.data

data class LibraryInfo(
    val libraryId: String,
    val displayName: String,
    val upstreamRepo: String,
    val licenseSpdx: String,
    val requiresAttribution: Boolean,
    val attributionTemplate: String,
    val baseFetchUrl: String,
    val iconCount: Int = 0
)

data class CachedIconMeta(
    val iconId: String,
    val localSvgPath: String,
    val fetchedAtMs: Long,
    val lastUsedAtMs: Long,
    val pinned: Boolean,
    val aiReviewed: Boolean,
    val aiTags: String?,
    val aiDescription: String?,
    val aiRecommendedStyle: String?,
    val aiRecommendedInvert: Boolean
)

data class IndexedIcon(
    val iconId: String,
    val libraryId: String,
    val name: String,
    val displayName: String,
    val category: String,
    val tags: String,
    val author: String?,
    val relPath: String,
    val defaultThermalHint: String,
    val baseFetchUrl: String,
    val licenseSpdx: String,
    val upstreamRepo: String,
    val cached: CachedIconMeta? = null
) {
    val fetchUrl: String
        get() = if (baseFetchUrl.isBlank()) "" else baseFetchUrl.trimEnd('/') + "/" + relPath.trimStart('/')

    val sourcePageUrl: String
        get() = upstreamRepo
}

data class IconSearchOutcome(
    val results: List<IndexedIcon>,
    val matchedRelatedTerms: List<String> = emptyList(),
    val usedBroadMatch: Boolean = false
)

enum class SeedSearchStrategy {
    NONE,
    REGULAR_KEYWORD,
    AI_WHEN_AVAILABLE
}

data class ContextSeedPlan(
    val strategy: SeedSearchStrategy,
    val queryText: String
)

object IconSearchQueryHelper {
    private val TOKEN_SPLIT = Regex("[^a-zA-Z0-9]+")
    private val FTS_RESERVED = setOf("and", "or", "not", "near")
    private val BULLET_PREFIX_REGEX = Regex("^(?:[•●▪◦‣⁃\\-*]+|\\d+[.)])\\s*")
    private val SENTENCE_PUNCTUATION_REGEX = Regex("[?;():\"]|\\.(?=\\s|$)")
    private val EDGE_SIMPLE_PUNCTUATION_REGEX = Regex("^[!.,?\"'\\s]+|[!.,?\"'\\s]+$")

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "from", "that", "this", "these", "those",
        "into", "onto", "out", "off", "over", "under", "until", "about", "after",
        "before", "your", "you", "yours", "our", "ours", "their", "they", "them",
        "are", "was", "were", "been", "being", "have", "has", "had", "will",
        "would", "could", "should", "can", "cant", "dont", "doesnt", "didnt",
        "isnt", "arent", "wont", "wasnt", "werent", "not", "no", "yes", "if",
        "then", "else", "but", "or", "so", "to", "of", "in", "on", "at", "by",
        "as", "is", "it", "its", "be", "do", "does", "did", "up", "down", "all",
        "any", "each", "every", "end", "get", "got", "add", "stay", "keep",
        "make", "take", "give", "just", "very", "more", "most", "some", "only",
        "also", "remember", "quickly", "unplanned", "losing", "establish",
        "subtract", "parts", "when", "where", "what", "who", "why", "how",
        "here", "there", "please", "thank", "thanks", "let", "lets", "youre",
        "theyre", "hes", "shes", "thats", "theres", "whats", "need", "want",
        "use", "used", "using", "try", "come", "back", "still", "even", "much",
        "many", "such", "than", "too", "now", "well", "way", "new", "one", "two"
    )

    private val OFFLINE_SYNONYMS: Map<String, List<String>> = mapOf(
        "puppy" to listOf("dog", "paw", "bone"),
        "doggy" to listOf("dog", "paw", "bone"),
        "pooch" to listOf("dog", "paw", "bone"),
        "canine" to listOf("dog", "paw", "bone"),
        "hound" to listOf("dog", "paw", "bone"),
        "kitty" to listOf("cat", "paw"),
        "kitten" to listOf("cat", "paw"),
        "feline" to listOf("cat", "paw"),
        "bunny" to listOf("rabbit"),
        "hare" to listOf("rabbit"),
        "pet" to listOf("paw", "dog", "cat"),
        "bday" to listOf("birthday", "cake", "balloon", "party"),
        "birthday" to listOf("birthday", "cake", "balloon", "party", "gift", "candle", "confetti"),
        "celebrate" to listOf("party", "balloon", "confetti", "cake"),
        "celebration" to listOf("party", "balloon", "confetti", "cake"),
        "fiesta" to listOf("party", "balloon", "confetti", "cake"),
        "xmas" to listOf("christmas", "santa", "tree", "snowflake"),
        "yuletide" to listOf("christmas", "santa", "tree", "snowflake"),
        "spooky" to listOf("pumpkin", "ghost", "skull", "bat"),
        "halloween" to listOf("pumpkin", "ghost", "skull", "bat"),
        "valentine" to listOf("heart", "rose"),
        "romance" to listOf("heart", "rose"),
        "wedding" to listOf("ring", "heart", "cake", "bell"),
        "marriage" to listOf("ring", "heart", "cake", "bell"),
        "bride" to listOf("ring", "heart", "cake", "bell"),
        "groom" to listOf("ring", "heart", "cake", "bell"),
        "graduation" to listOf("school", "book", "award"),
        "grad" to listOf("school", "book", "award"),
        "thanksgiving" to listOf("leaf", "pumpkin", "turkey"),
        "autumn" to listOf("leaf", "pumpkin", "turkey"),
        "easter" to listOf("egg", "rabbit", "bunny"),
        "camping" to listOf("tent", "campfire", "mountain", "tree", "compass"),
        "camp" to listOf("tent", "campfire", "mountain", "tree", "compass"),
        "hiking" to listOf("tent", "campfire", "mountain", "tree", "compass"),
        "hike" to listOf("tent", "campfire", "mountain", "tree", "compass"),
        "outdoors" to listOf("tent", "campfire", "mountain", "tree", "compass"),
        "beach" to listOf("sun", "palm", "wave", "umbrella"),
        "summer" to listOf("sun", "palm", "wave", "umbrella"),
        "tropical" to listOf("sun", "palm", "wave", "umbrella"),
        "vacation" to listOf("sun", "palm", "wave", "umbrella"),
        "winter" to listOf("snowflake", "snow", "snowman", "ice"),
        "cold" to listOf("snowflake", "snow", "snowman", "ice"),
        "frost" to listOf("snowflake", "snow", "snowman", "ice"),
        "space" to listOf("rocket", "planet", "star", "moon", "astronaut"),
        "astronomy" to listOf("rocket", "planet", "star", "moon", "astronaut"),
        "galaxy" to listOf("rocket", "planet", "star", "moon", "astronaut"),
        "winner" to listOf("trophy", "medal", "crown", "star"),
        "champion" to listOf("trophy", "medal", "crown", "star"),
        "prize" to listOf("trophy", "medal", "crown", "star"),
        "award" to listOf("trophy", "medal", "crown", "star"),
        "king" to listOf("crown", "castle", "tiara"),
        "queen" to listOf("crown", "castle", "tiara"),
        "royal" to listOf("crown", "castle", "tiara"),
        "princess" to listOf("crown", "castle", "tiara"),
        "prince" to listOf("crown", "castle", "tiara"),
        "money" to listOf("coin", "currency", "wallet", "bank", "tag"),
        "cash" to listOf("coin", "currency", "wallet", "bank", "tag"),
        "dollar" to listOf("coin", "currency", "wallet", "bank", "tag"),
        "sale" to listOf("coin", "currency", "wallet", "bank", "tag"),
        "airplane" to listOf("plane", "airplane", "flight", "aircraft"),
        "plane" to listOf("plane", "airplane", "flight", "aircraft"),
        "jet" to listOf("plane", "airplane", "flight", "aircraft"),
        "flight" to listOf("plane", "airplane", "flight", "aircraft"),
        "automobile" to listOf("car", "truck", "bus"),
        "auto" to listOf("car", "truck", "bus"),
        "vehicle" to listOf("car", "truck", "bus"),
        "bike" to listOf("bicycle", "bike"),
        "cycling" to listOf("bicycle", "bike"),
        "kid" to listOf("baby", "child", "family"),
        "child" to listOf("baby", "child", "family"),
        "children" to listOf("baby", "child", "family"),
        "toddler" to listOf("baby", "child", "family"),
        "pregnant" to listOf("baby", "stork"),
        "pregnancy" to listOf("baby", "stork"),
        "pregnancies" to listOf("baby", "stork"),
        "maternity" to listOf("baby", "stork"),
        "food" to listOf("restaurant", "pizza", "burger", "fork", "utensils"),
        "eat" to listOf("restaurant", "pizza", "burger", "fork", "utensils"),
        "dinner" to listOf("restaurant", "pizza", "burger", "fork", "utensils"),
        "lunch" to listOf("restaurant", "pizza", "burger", "fork", "utensils"),
        "bbq" to listOf("grill", "fire", "flame"),
        "barbecue" to listOf("grill", "fire", "flame"),
        "cookout" to listOf("grill", "fire", "flame"),
        "drink" to listOf("cup", "glass", "coffee", "beer", "wine"),
        "beverage" to listOf("cup", "glass", "coffee", "beer", "wine"),
        "cocktail" to listOf("cup", "glass", "coffee", "beer", "wine"),
        "coffee" to listOf("coffee", "cup", "mug"),
        "espresso" to listOf("coffee", "cup", "mug"),
        "latte" to listOf("coffee", "cup", "mug"),
        "cafe" to listOf("coffee", "cup", "mug"),
        "music" to listOf("music", "note", "guitar", "headphones"),
        "song" to listOf("music", "note", "guitar", "headphones"),
        "tune" to listOf("music", "note", "guitar", "headphones"),
        "concert" to listOf("music", "note", "guitar", "headphones"),
        "gaming" to listOf("gamepad", "controller", "dice", "joystick"),
        "gamer" to listOf("gamepad", "controller", "dice", "joystick"),
        "sport" to listOf("trophy", "ball", "medal", "dumbbell"),
        "athletic" to listOf("trophy", "ball", "medal", "dumbbell"),
        "fitness" to listOf("trophy", "ball", "medal", "dumbbell"),
        "fantasy" to listOf("dragon", "sword", "shield", "wand", "dice", "castle"),
        "dnd" to listOf("dragon", "sword", "shield", "wand", "dice", "castle"),
        "rpg" to listOf("dragon", "sword", "shield", "wand", "dice", "castle"),
        "wizard" to listOf("dragon", "sword", "shield", "wand", "dice", "castle"),
        "magic" to listOf("dragon", "sword", "shield", "wand", "dice", "castle"),
        "danger" to listOf("warning", "alert", "skull", "shield"),
        "caution" to listOf("warning", "alert", "skull", "shield"),
        "hazard" to listOf("warning", "alert", "skull", "shield"),
        "jail" to listOf("prison", "handcuffs", "police", "siren"),
        "prison" to listOf("prison", "handcuffs", "police", "siren"),
        "arrest" to listOf("prison", "handcuffs", "police", "siren"),
        "arrested" to listOf("prison", "handcuffs", "police", "siren"),
        "inmate" to listOf("prison", "handcuffs", "police"),
        "convict" to listOf("prison", "handcuffs", "police"),
        "judge" to listOf("gavel", "judge", "scale", "balance"),
        "court" to listOf("gavel", "judge", "scale", "balance"),
        "courtroom" to listOf("gavel", "judge", "scale", "balance"),
        "law" to listOf("gavel", "judge", "scale", "balance"),
        "legal" to listOf("gavel", "judge", "scale", "balance"),
        "lawsuit" to listOf("gavel", "judge", "scale", "balance"),
        "hospital" to listOf("hospital", "ambulance", "bandage", "medical", "cross"),
        "er" to listOf("hospital", "ambulance", "bandage", "medical"),
        "emergency" to listOf("hospital", "ambulance", "siren", "warning"),
        "clinic" to listOf("hospital", "ambulance", "bandage", "medical"),
        "injury" to listOf("hospital", "ambulance", "bandage", "medical"),
        "injured" to listOf("hospital", "ambulance", "bandage", "medical"),
        "medical" to listOf("hospital", "ambulance", "bandage", "medical"),
        "newspaper" to listOf("newspaper", "news", "megaphone"),
        "news" to listOf("newspaper", "news", "megaphone"),
        "headline" to listOf("newspaper", "news", "megaphone"),
        "headlines" to listOf("newspaper", "news", "megaphone"),
        "press" to listOf("newspaper", "news", "megaphone"),
        "death" to listOf("skull", "coffin", "grave"),
        "dead" to listOf("skull", "coffin", "grave"),
        "die" to listOf("skull", "coffin", "grave"),
        "dying" to listOf("skull", "coffin", "grave"),
        "funeral" to listOf("skull", "coffin", "grave"),
        "fatal" to listOf("skull", "coffin", "grave"),
        "rule" to listOf("checklist", "clipboard", "list", "warning"),
        "rules" to listOf("checklist", "clipboard", "list", "warning"),
        "guideline" to listOf("checklist", "clipboard", "list", "warning"),
        "guidelines" to listOf("checklist", "clipboard", "list", "warning"),
        "checklist" to listOf("checklist", "clipboard", "list"),
        "todo" to listOf("checklist", "clipboard", "list"),
        "dominance" to listOf("crown", "muscle", "fist", "trophy"),
        "dominant" to listOf("crown", "muscle", "fist", "trophy"),
        "alpha" to listOf("crown", "muscle", "fist", "trophy"),
        "boss" to listOf("crown", "muscle", "fist", "trophy"),
        "tough" to listOf("crown", "muscle", "fist", "trophy"),
        "strong" to listOf("muscle", "fist", "trophy"),
        "muscle" to listOf("muscle", "fist", "dumbbell"),
        "prohibited" to listOf("prohibited", "ban", "warning", "alert"),
        "forbidden" to listOf("prohibited", "ban", "warning", "alert"),
        "illegal" to listOf("prohibited", "ban", "warning", "handcuffs"),
        "banned" to listOf("prohibited", "ban", "warning"),
        "weekend" to listOf("calendar", "party", "beer", "sun"),
        "friday" to listOf("calendar", "party", "beer"),
        "saturday" to listOf("calendar", "party", "sun"),
        "sunday" to listOf("calendar", "sun"),
        "monday" to listOf("calendar", "gavel"),
        "garage" to listOf("box", "archive", "package", "warehouse", "wrench"),
        "storage" to listOf("box", "archive", "package", "warehouse"),
        "bin" to listOf("box", "archive", "package"),
        "tote" to listOf("box", "archive", "package"),
        "lights" to listOf("bulb", "plug", "bolt", "lamp"),
        "extension" to listOf("plug", "cable", "bolt"),
        "cord" to listOf("plug", "cable", "wire"),
        "cords" to listOf("plug", "cable", "wire"),
        "electric" to listOf("plug", "bolt", "bulb"),
        "wifi" to listOf("wifi", "router", "signal", "antenna"),
        "wireless" to listOf("wifi", "router", "signal", "antenna"),
        "router" to listOf("wifi", "router", "signal"),
        "internet" to listOf("wifi", "globe", "router"),
        "network" to listOf("wifi", "router", "signal"),
        "shipping" to listOf("truck", "package", "box", "mail"),
        "package" to listOf("package", "box", "truck"),
        "parcel" to listOf("package", "box", "truck"),
        "address" to listOf("mail", "home", "map", "envelope"),
        "delivery" to listOf("truck", "package", "box"),
        "smiley" to listOf("happy", "smile", "face", "emoji"),
        "smile" to listOf("happy", "smile", "face", "emoji"),
        "joy" to listOf("happy", "smile", "face", "emoji"),
        "photo" to listOf("camera", "image", "photo"),
        "picture" to listOf("camera", "image", "photo"),
        "pic" to listOf("camera", "image", "photo"),
        "mail" to listOf("mail", "envelope", "message"),
        "letter" to listOf("mail", "envelope", "message"),
        "email" to listOf("mail", "envelope", "message"),
        "house" to listOf("home", "house"),
        "home" to listOf("home", "house"),
        "ocean" to listOf("wave", "anchor", "fish", "ship"),
        "sea" to listOf("wave", "anchor", "fish", "ship"),
        "nautical" to listOf("wave", "anchor", "fish", "ship"),
        "forest" to listOf("tree", "pine", "leaf"),
        "woods" to listOf("tree", "pine", "leaf"),
        "bird" to listOf("bird", "feather", "owl", "eagle", "duck"),
        "birdie" to listOf("bird", "feather", "owl", "eagle", "duck"),
        "horse" to listOf("horse", "unicorn"),
        "pony" to listOf("horse", "unicorn"),
        "bug" to listOf("bug", "bee", "butterfly", "spider"),
        "insect" to listOf("bug", "bee", "butterfly", "spider")
    )

    private fun normalizeApostrophes(raw: String): String =
        raw.replace("'", "").replace("’", "")

    fun isStopWord(token: String): Boolean {
        val clean = normalizeApostrophes(token).trim().lowercase()
        return clean.isEmpty() || clean in STOP_WORDS || clean in FTS_RESERVED
    }

    fun extractTokens(raw: String): List<String> = normalizeApostrophes(raw).lowercase()
        .split(TOKEN_SPLIT)
        .map { it.trim() }
        .filter { it.length >= 2 && it !in FTS_RESERVED }
        .distinct()
        .take(8)

    fun extractContentTokens(raw: String, maxTokens: Int = 12): List<String> {
        val allNormalized = normalizeApostrophes(raw).lowercase()
            .split(TOKEN_SPLIT)
            .map { it.trim() }
            .filter { it.length >= 2 && it !in FTS_RESERVED }
            .distinct()
        if (allNormalized.isEmpty()) return emptyList()
        val content = allNormalized.filterNot { it in STOP_WORDS }
        return (if (content.isNotEmpty()) content else allNormalized).take(maxTokens)
    }

    fun planContextSeed(rawContext: String?): ContextSeedPlan {
        val trimmed = rawContext?.trim().orEmpty()
        if (trimmed.isEmpty()) return ContextSeedPlan(SeedSearchStrategy.NONE, "")

        val nonBlankLines = trimmed.lines()
            .map { line ->
                line.trim()
                    .replace(BULLET_PREFIX_REGEX, "")
                    .replace(Regex("\\s+"), " ")
                    .trim()
            }
            .filter { it.isNotEmpty() }

        if (nonBlankLines.isEmpty()) return ContextSeedPlan(SeedSearchStrategy.NONE, "")

        val hasBulletMarkers = trimmed.lines().any { BULLET_PREFIX_REGEX.containsMatchIn(it.trim()) }
        val joinedRaw = nonBlankLines.joinToString("; ")
        if (joinedRaw.none { it.isLetterOrDigit() }) {
            return ContextSeedPlan(SeedSearchStrategy.NONE, "")
        }
        val wordCount = extractTokens(joinedRaw).size
        val hasSentencePunctuation = SENTENCE_PUNCTUATION_REGEX.containsMatchIn(trimmed)
        val isComplex = nonBlankLines.size > 1 ||
            hasBulletMarkers ||
            hasSentencePunctuation ||
            joinedRaw.length > 40 ||
            wordCount > 4

        return if (isComplex) {
            ContextSeedPlan(
                strategy = SeedSearchStrategy.AI_WHEN_AVAILABLE,
                queryText = joinedRaw.take(500)
            )
        } else {
            val cleaned = EDGE_SIMPLE_PUNCTUATION_REGEX.replace(nonBlankLines.first(), "")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isEmpty()) {
                ContextSeedPlan(SeedSearchStrategy.NONE, "")
            } else {
                val hasLetters = cleaned.any { it.isLetter() }
                val finalQuery = if (hasLetters && cleaned == cleaned.uppercase()) {
                    cleaned.lowercase()
                } else {
                    cleaned
                }
                ContextSeedPlan(
                    strategy = SeedSearchStrategy.REGULAR_KEYWORD,
                    queryText = finalQuery.take(500)
                )
            }
        }
    }

    fun stemToken(token: String): String = when {
        token.length > 4 && token.endsWith("ies") -> token.dropLast(3) + "y"
        token.length > 4 && (
            token.endsWith("ches") ||
                token.endsWith("shes") ||
                token.endsWith("xes") ||
                token.endsWith("zes") ||
                token.endsWith("sses")
            ) -> token.dropLast(2)
        token.length > 3 &&
            token.endsWith("s") &&
            !token.endsWith("ss") &&
            !token.endsWith("us") &&
            !token.endsWith("is") -> token.dropLast(1)
        else -> token
    }

    /**
     * Converts arbitrary user text into a safe FTS4 MATCH expression using prefix terms.
     * Prevents syntax errors from quotes, hyphens, colons, or boolean keywords.
     */
    fun buildSafeFtsQuery(raw: String): String {
        val tokens = extractTokens(raw)
        if (tokens.isEmpty()) return ""
        return tokens.joinToString(" ") { "$it*" }
    }

    fun buildSafeFtsQueryFromTokens(tokens: List<String>): String {
        val clean = tokens.flatMap(::extractTokens).distinct().take(12)
        if (clean.isEmpty()) return ""
        return clean.joinToString(" ") { "$it*" }
    }

    fun buildStemmedFtsQuery(raw: String): String {
        val stemmed = extractTokens(raw)
            .map(::stemToken)
            .distinct()
        if (stemmed.isEmpty()) return ""
        return stemmed.joinToString(" ") { "$it*" }
    }

    fun findOfflineSynonyms(
        raw: String,
        includeMatchedSourceTokens: Boolean = false
    ): List<String> {
        val tokens = extractContentTokens(raw, maxTokens = 24)
        if (tokens.isEmpty()) return emptyList()
        val originalSet = tokens.toSet()
        val expanded = buildList {
            for (token in tokens) {
                val stemmed = stemToken(token)
                val directHits = OFFLINE_SYNONYMS[token]
                val stemHits = if (stemmed != token) OFFLINE_SYNONYMS[stemmed] else null
                if (includeMatchedSourceTokens && (directHits != null || stemHits != null)) {
                    add(token)
                }
                directHits?.forEach { add(it) }
                stemHits?.forEach { add(it) }
            }
        }.distinct()
        return if (includeMatchedSourceTokens) {
            expanded
        } else {
            expanded.filter { it !in originalSet }
        }
    }

    fun buildOrFtsQuery(tokens: List<String>): String {
        val clean = tokens.flatMap(::extractTokens)
            .distinct()
            .take(12)
        if (clean.isEmpty()) return ""
        return clean.joinToString(" OR ") { "$it*" }
    }

    fun scoreIconMatch(icon: IndexedIcon, queryTokens: List<String>): Double {
        val cleanTokens = queryTokens.flatMap(::extractTokens)
            .flatMap { tok ->
                val stem = stemToken(tok)
                if (stem != tok) listOf(tok, stem) else listOf(tok)
            }
            .distinct()
        if (cleanTokens.isEmpty()) return 0.0

        val dispLower = icon.displayName.lowercase().trim()
        val nameSpaces = icon.name.lowercase().replace('-', ' ').replace('_', ' ').trim()
        val tagsLower = icon.tags.lowercase()
        val catLower = icon.category.lowercase()

        val dispWords = dispLower.split(TOKEN_SPLIT).filter { it.isNotEmpty() }.toSet()
        val nameWords = nameSpaces.split(TOKEN_SPLIT).filter { it.isNotEmpty() }.toSet()
        val tagWords = tagsLower.split(TOKEN_SPLIT).filter { it.isNotEmpty() }.toSet()
        val catWords = catLower.split(TOKEN_SPLIT).filter { it.isNotEmpty() }.toSet()

        var bestScore = -1.0
        var matchedCount = 0

        for (tok in cleanTokens) {
            var tokenScore = -1.0
            when {
                dispLower == tok || nameSpaces == tok -> tokenScore = 100.0
                tok in dispWords || tok in nameWords -> tokenScore = 75.0
                dispLower.startsWith(tok) || nameSpaces.startsWith(tok) -> tokenScore = 55.0
                dispLower.contains(tok) || nameSpaces.contains(tok) -> tokenScore = 35.0
            }
            when {
                tok in tagWords -> tokenScore = maxOf(tokenScore, 25.0) + if (tokenScore >= 0) 6.0 else 0.0
                tok in catWords -> tokenScore = maxOf(tokenScore, 15.0) + if (tokenScore >= 0) 3.0 else 0.0
                tagsLower.contains(tok) || catLower.contains(tok) ->
                    tokenScore = maxOf(tokenScore, 8.0) + if (tokenScore >= 0) 2.0 else 0.0
            }
            if (tokenScore >= 0.0) {
                matchedCount++
                if (tokenScore > bestScore) bestScore = tokenScore
            }
        }

        if (bestScore < 0.0) return -1.0

        var total = bestScore + (matchedCount - 1) * 12.0
        val explicitBrandQuery = cleanTokens.any { it == "brand" || it == "logo" }
        if (!explicitBrandQuery && (
                icon.name.lowercase().startsWith("brand-") ||
                    dispLower.startsWith("brand ")
                )
        ) {
            total -= 45.0
        }
        total -= minOf(icon.displayName.length, 30) * 0.25
        return total
    }

    fun rankIcons(
        candidates: List<IndexedIcon>,
        queryTokens: List<String>,
        limit: Int
    ): List<IndexedIcon> {
        if (candidates.isEmpty() || limit <= 0) return emptyList()
        if (queryTokens.isEmpty()) return candidates.take(limit)
        return candidates
            .asSequence()
            .mapNotNull { icon ->
                val score = scoreIconMatch(icon, queryTokens)
                if (score < 0.0) null else icon to score
            }
            .sortedWith(
                compareByDescending<Pair<IndexedIcon, Double>> { it.second }
                    .thenBy { it.first.displayName.length }
                    .thenBy { it.first.displayName }
            )
            .map { it.first }
            .take(limit)
            .toList()
    }

    fun interleaveIconGroups(
        groups: List<List<IndexedIcon>>,
        limit: Int = 80
    ): List<IndexedIcon> {
        if (groups.isEmpty() || limit <= 0) return emptyList()
        val nonEmpty = groups.filter { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) return emptyList()

        val merged = ArrayList<IndexedIcon>(minOf(limit, 128))
        val seenIds = HashSet<String>()
        val seenNamesPass1 = HashSet<String>()
        val cursors = IntArray(nonEmpty.size)

        // Pass 1: diversify across groups AND distinct display names so duplicates
        // of the exact same concept across 5 libraries don't crowd the top slots.
        var round = 0
        while (merged.size < limit && round < 2) {
            var addedThisRound = false
            for (gIdx in nonEmpty.indices) {
                if (merged.size >= limit) break
                val group = nonEmpty[gIdx]
                var pickedForGroup = 0
                var scan = cursors[gIdx]
                while (scan < group.size && pickedForGroup < 1) {
                    val item = group[scan]
                    scan++
                    val normName = item.displayName.lowercase().trim()
                    if (item.iconId !in seenIds && normName !in seenNamesPass1) {
                        seenIds.add(item.iconId)
                        seenNamesPass1.add(normName)
                        merged.add(item)
                        pickedForGroup++
                        addedThisRound = true
                    }
                }
                // Only advance cursor past items we actually consumed if we found one,
                // otherwise leave cursor where it was for Pass 2.
                if (pickedForGroup > 0) {
                    cursors[gIdx] = scan
                }
            }
            if (!addedThisRound) break
            round++
        }

        // Pass 2: fill remaining slots round-robin (2 per group per turn), deduplicating by iconId.
        val cursorsPass2 = IntArray(nonEmpty.size)
        while (merged.size < limit) {
            var addedAny = false
            for (gIdx in nonEmpty.indices) {
                if (merged.size >= limit) break
                val group = nonEmpty[gIdx]
                var picked = 0
                while (cursorsPass2[gIdx] < group.size && picked < 2 && merged.size < limit) {
                    val item = group[cursorsPass2[gIdx]++]
                    if (seenIds.add(item.iconId)) {
                        merged.add(item)
                        picked++
                        addedAny = true
                    }
                }
            }
            if (!addedAny) break
        }
        return merged
    }
}
