package com.creuzerm.thermalbanner.icons.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

class LanVisionIconBackend(
    private val configProvider: () -> LanVisionConfig
) : IconAiBackend {

    override val backendId: String = "lan_vision"
    override val displayName: String = "LAN Vision Server"
    override val supportsVision: Boolean = true

    override suspend fun isReady(): Boolean {
        val cfg = configProvider()
        return cfg.enabled && cfg.baseUrl.isNotBlank() && cfg.modelName.isNotBlank()
    }

    override suspend fun reviewIcon(request: IconReviewRequest): IconAiReviewResult =
        withContext(Dispatchers.IO) {
            val cfg = configProvider()
            require(cfg.enabled && cfg.baseUrl.isNotBlank()) { "LAN Vision endpoint is not configured" }
            val prompt = AiResponseParser.buildIconReviewPrompt(request)
            val reply = invokeVisionChat(cfg, prompt, request.previewPngBytes)
            AiResponseParser.parseAiReviewJson(reply)
        }

    override suspend fun expandThemeSearch(themeQuery: String): List<String> =
        withContext(Dispatchers.IO) {
            val cfg = configProvider()
            require(cfg.enabled && cfg.baseUrl.isNotBlank()) { "LAN Vision endpoint is not configured" }
            val prompt = AiResponseParser.buildThemeSearchPrompt(themeQuery)
            val reply = invokeVisionChat(cfg, prompt, null)
            AiResponseParser.parseThemeExpansionJson(reply)
        }

    private fun invokeVisionChat(
        cfg: LanVisionConfig,
        prompt: String,
        pngBytes: ByteArray?
    ): String {
        val base = cfg.baseUrl.trim().trimEnd('/')
        require(base.startsWith("http://") || base.startsWith("https://")) {
            "LAN URL must begin with http:// or https://"
        }
        val b64 = if (pngBytes != null && pngBytes.isNotEmpty()) {
            Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        } else {
            null
        }

        val (endpointUrl, bodyJson) = when (cfg.apiType) {
            LanApiType.OLLAMA -> {
                val msg = JSONObject().apply {
                    put("role", "user")
                    put("content", prompt)
                    if (b64 != null) {
                        put("images", JSONArray().apply { put(b64) })
                    }
                }
                val payload = JSONObject().apply {
                    put("model", cfg.modelName.trim())
                    put("stream", false)
                    put("think", false)
                    put("messages", JSONArray().apply { put(msg) })
                }
                "$base/api/chat" to payload.toString()
            }

            LanApiType.OPENAI_COMPATIBLE -> {
                val contentArr = JSONArray().apply {
                    put(JSONObject().apply {
                        put("type", "text")
                        put("text", prompt)
                    })
                    if (b64 != null) {
                        put(JSONObject().apply {
                            put("type", "image_url")
                            put("image_url", JSONObject().apply {
                                put("url", "data:image/png;base64,$b64")
                            })
                        })
                    }
                }
                val msg = JSONObject().apply {
                    put("role", "user")
                    put("content", contentArr)
                }
                val payload = JSONObject().apply {
                    put("model", cfg.modelName.trim())
                    put("temperature", 0.1)
                    put("messages", JSONArray().apply { put(msg) })
                }
                "$base/v1/chat/completions" to payload.toString()
            }
        }

        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 90_000
            setRequestProperty("Content-Type", "application/json")
            if (cfg.apiKey.isNotBlank()) {
                setRequestProperty("Authorization", "Bearer ${cfg.apiKey.trim()}")
            }
        }
        try {
            conn.outputStream.use { it.write(bodyJson.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val out = ByteArrayOutputStream()
            stream?.use { it.copyTo(out) }
            val rawResp = out.toString(Charsets.UTF_8.name())
            require(code in 200..299) { "LAN endpoint HTTP $code: ${rawResp.take(180)}" }

            val respObj = JSONObject(rawResp)
            return when (cfg.apiType) {
                LanApiType.OLLAMA -> respObj.optJSONObject("message")?.optString("content").orEmpty()
                LanApiType.OPENAI_COMPATIBLE -> respObj.optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    .orEmpty()
            }
        } finally {
            conn.disconnect()
        }
    }
}
