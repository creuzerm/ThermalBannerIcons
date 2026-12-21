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

object IconSearchQueryHelper {
    private val TOKEN_SPLIT = Regex("[^a-zA-Z0-9]+")
    private val FTS_RESERVED = setOf("and", "or", "not", "near")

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

    fun extractTokens(raw: String): List<String> = raw.lowercase()
        .split(TOKEN_SPLIT)
        .map { it.trim() }
        .filter { it.length >= 2 && it !in FTS_RESERVED }
        .distinct()
        .take(8)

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

    fun buildStemmedFtsQuery(raw: String): String {
        val stemmed = extractTokens(raw)
            .map(::stemToken)
            .distinct()
        if (stemmed.isEmpty()) return ""
        return stemmed.joinToString(" ") { "$it*" }
    }

    fun findOfflineSynonyms(raw: String): List<String> {
        val tokens = extractTokens(raw)
        if (tokens.isEmpty()) return emptyList()
        val originalSet = tokens.toSet()
        return buildList {
            for (token in tokens) {
                val stemmed = stemToken(token)
                OFFLINE_SYNONYMS[token]?.forEach { add(it) }
                if (stemmed != token) {
                    OFFLINE_SYNONYMS[stemmed]?.forEach { add(it) }
                }
            }
        }
            .distinct()
            .filter { it !in originalSet }
    }

    fun buildOrFtsQuery(tokens: List<String>): String {
        val clean = tokens.flatMap(::extractTokens)
            .distinct()
            .take(12)
        if (clean.isEmpty()) return ""
        return clean.joinToString(" OR ") { "$it*" }
    }
}
