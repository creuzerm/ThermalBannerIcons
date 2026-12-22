package com.creuzerm.thermalbanner.icons.ai

import com.creuzerm.thermalbanner.icons.data.IconSearchQueryHelper
import org.json.JSONObject

enum class AiBackendMode(val displayName: String) {
    OFF("Off (Deterministic Sanitizer Only)"),
    LITERT_LM("On-Device LiteRT-LM"),
    LAN_ENDPOINT("Local LAN Vision Server")
}

enum class LanApiType(val displayName: String) {
    OLLAMA("Ollama (/api/chat)"),
    OPENAI_COMPATIBLE("OpenAI-Compatible (/v1/chat/completions)")
}

data class LanVisionConfig(
    val enabled: Boolean = false,
    val baseUrl: String = "",
    val apiType: LanApiType = LanApiType.OLLAMA,
    val modelName: String = "",
    val apiKey: String = ""
)

data class AiModelPreset(
    val id: String,
    val displayName: String,
    val fileName: String,
    val downloadUrl: String,
    val approxSizeLabel: String,
    val supportsVision: Boolean,
    val description: String,
    val minExpectedBytes: Long = 0L
)

object AiModelRegistry {
    val PRESETS: List<AiModelPreset> = listOf(
        AiModelPreset(
            id = "gemma4-e2b",
            displayName = "Gemma 4 E2B (Recommended)",
            fileName = "gemma-4-E2B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
            approxSizeLabel = "2.48 GB",
            supportsVision = true,
            description = "Balanced multimodal vision + text model for thermal printability and visual sanity checks.",
            minExpectedBytes = 2_000_000_000L
        ),
        AiModelPreset(
            id = "gemma4-e4b",
            displayName = "Gemma 4 E4B (High Accuracy)",
            fileName = "gemma-4-E4B-it.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
            approxSizeLabel = "3.49 GB",
            supportsVision = true,
            description = "Higher-capacity multimodal model for flagship devices with 12 GB+ RAM.",
            minExpectedBytes = 3_000_000_000L
        ),
        AiModelPreset(
            id = "north-micro-vision",
            displayName = "North Micro Vision Instruct",
            fileName = "North-Micro-Vision-Instruct.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/North-Micro-Vision-Instruct/resolve/main/North-Micro-Vision-Instruct.litertlm",
            approxSizeLabel = "~0.8 GB",
            supportsVision = true,
            description = "Lightweight vision-language preset for lower-RAM Android devices."
        )
    )
}

data class IconReviewRequest(
    val iconId: String,
    val displayName: String,
    val sourceLibrary: String,
    val tags: String,
    val sanitizedSvg: String,
    val previewPngBytes: ByteArray?
)

data class IconAiReviewResult(
    val thermalScore: Int,
    val matchesConcept: Boolean,
    val safetyFlag: String,
    val issues: List<String>,
    val recommendedStyle: String,
    val recommendedInvert: Boolean,
    val recommendedMinWidthInches: Float,
    val generatedTags: List<String>,
    val summary: String
)

interface IconAiBackend {
    val backendId: String
    val displayName: String
    val supportsVision: Boolean
    suspend fun isReady(): Boolean
    suspend fun reviewIcon(request: IconReviewRequest): IconAiReviewResult
    suspend fun expandThemeSearch(themeQuery: String): List<String>
}

object AiResponseParser {

    fun buildIconReviewPrompt(
        request: IconReviewRequest,
        includeSvgSnippet: Boolean = request.previewPngBytes == null
    ): String {
        val svgLine = if (includeSvgSnippet) {
            "SVG Snippet: ${request.sanitizedSvg.take(400)}"
        } else {
            "SVG Bytes: ${request.sanitizedSvg.length}"
        }
        return """
        You are inspecting a monochrome thermal-printer icon before it prints at 203-300 DPI.
        Icon Name: ${request.displayName}
        Library: ${request.sourceLibrary}
        Existing Tags: ${request.tags}
        $svgLine

        Evaluate the rendered preview image (or SVG structure if text-only) and return STRICT JSON only:
        {
          "thermal_score": 0-100,
          "matches_concept": true/false,
          "safety_flag": "OK" or "WARN",
          "issues": ["inverted_background", "thin_hairlines", "dense_solid_fill", "clipped", "concept_mismatch"],
          "recommended_style": "SOLID" | "OUTLINE" | "INVERT",
          "recommended_invert": true/false,
          "recommended_min_width_inches": 0.5-4.0,
          "generated_tags": ["tag1", "tag2", "tag3", "tag4", "tag5"],
          "summary": "One concise sentence on thermal printability."
        }
        """.trimIndent()
    }

    fun buildThemeSearchPrompt(themeQuery: String): String {
        val cleanedTheme = themeQuery
            .replace("\"\"\"", "\"")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(600)
        return """
            You select search keywords for a monochrome icon library (Material, Tabler, Game-icons, Emoji) to illustrate a printed thermal banner or label.
            Read the full banner/label text—including humor, idioms, checklists, or warnings—and output 6 to 10 concrete, drawable single-word icon nouns.

            Rules:
            - Translate abstract concepts, jokes, rules, or slang into concrete visual objects or symbols (e.g., rules/guidelines -> "checklist", "warning"; trouble/arrest/jail -> "handcuffs", "prison", "siren"; court/judge -> "gavel"; medical/injury -> "hospital", "ambulance"; party/celebration -> "cake", "balloon"; storage/tools -> "box", "wrench").
            - Never output abstract filler words, negations ("no", "not", "dont", "stay", "never"), or weekdays ("monday").
            - Order keywords from the strongest overarching banner symbol first to specific visual highlights.
            - Return STRICT JSON only: {"keywords": ["word1", "word2", ...]}

            Banner/Label Text: "$cleanedTheme"
        """.trimIndent()
    }

    fun extractJsonBlock(raw: String): String {
        val trimmed = raw.trim()
        val fenceMatch = Regex("```(?:json)?\\s*(\\{[\\s\\S]*?\\}|\\[[\\s\\S]*?\\])\\s*```", RegexOption.IGNORE_CASE)
            .find(trimmed)
        if (fenceMatch != null) return fenceMatch.groupValues[1]
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) return trimmed.substring(start, end + 1)
        return trimmed
    }

    fun parseAiReviewJson(raw: String): IconAiReviewResult {
        return runCatching {
            val obj = JSONObject(extractJsonBlock(raw))
            val issuesArr = obj.optJSONArray("issues")
            val issues = buildList {
                if (issuesArr != null) {
                    for (i in 0 until issuesArr.length()) {
                        val s = issuesArr.optString(i).trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val tagsArr = obj.optJSONArray("generated_tags")
            val tags = buildList {
                if (tagsArr != null) {
                    for (i in 0 until tagsArr.length()) {
                        val s = tagsArr.optString(i).trim().lowercase()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            }
            val styleRaw = obj.optString("recommended_style", "SOLID").uppercase()
            val style = if (styleRaw in setOf("SOLID", "OUTLINE", "INVERT")) styleRaw else "SOLID"
            val flagRaw = obj.optString("safety_flag", "OK").uppercase()
            val flag = if (flagRaw == "WARN") "WARN" else "OK"

            IconAiReviewResult(
                thermalScore = obj.optInt("thermal_score", 80).coerceIn(0, 100),
                matchesConcept = obj.optBoolean("matches_concept", true),
                safetyFlag = flag,
                issues = issues,
                recommendedStyle = style,
                recommendedInvert = obj.optBoolean("recommended_invert", false),
                recommendedMinWidthInches = obj.optDouble("recommended_min_width_inches", 1.0)
                    .toFloat().coerceIn(0.25f, 8.0f),
                generatedTags = tags,
                summary = obj.optString("summary", "Sanitized and checked for thermal contrast.")
                    .ifBlank { "Sanitized and checked for thermal contrast." }
            )
        }.getOrElse {
            IconAiReviewResult(
                thermalScore = 75,
                matchesConcept = true,
                safetyFlag = "OK",
                issues = emptyList(),
                recommendedStyle = "SOLID",
                recommendedInvert = false,
                recommendedMinWidthInches = 1.0f,
                generatedTags = emptyList(),
                summary = "Deterministic sanitizer passed (AI response unparsed)."
            )
        }
    }

    fun parseThemeExpansionJson(raw: String): List<String> {
        return runCatching {
            val obj = JSONObject(extractJsonBlock(raw))
            val arr = obj.optJSONArray("keywords") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val entry = arr.optString(i).trim()
                    if (entry.isEmpty()) continue
                    for (token in IconSearchQueryHelper.extractTokens(entry)) {
                        if (token.length >= 2 && !IconSearchQueryHelper.isStopWord(token)) {
                            add(token)
                        }
                    }
                }
            }.distinct().take(10)
        }.getOrDefault(emptyList())
    }
}
