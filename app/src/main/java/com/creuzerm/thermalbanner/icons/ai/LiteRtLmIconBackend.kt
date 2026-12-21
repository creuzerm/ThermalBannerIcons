package com.creuzerm.thermalbanner.icons.ai

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class LiteRtLmIconBackend(
    private val context: Context,
    private val modelFileProvider: () -> File?,
    override val supportsVision: Boolean = true
) : IconAiBackend, AutoCloseable {

    override val backendId: String = "litert_lm"
    override val displayName: String = "On-Device LiteRT-LM"

    private val mutex = Mutex()
    private var loadedPath: String? = null
    private var engine: Engine? = null
    @Volatile
    private var activeSupportsVision: Boolean = false

    override suspend fun isReady(): Boolean = withContext(Dispatchers.IO) {
        val f = modelFileProvider()
        f != null && f.exists() && f.length() > 1024L * 1024L
    }

    override suspend fun reviewIcon(request: IconReviewRequest): IconAiReviewResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val activeEngine = ensureEngineInitialized()
            val promptText = AiResponseParser.buildIconReviewPrompt(
                request = request,
                includeSvgSnippet = !activeSupportsVision
            )
            val reply = runSingleTurn(activeEngine, promptText, request.previewPngBytes)
            AiResponseParser.parseAiReviewJson(reply)
        }
    }

    override suspend fun expandThemeSearch(themeQuery: String): List<String> = mutex.withLock {
        withContext(Dispatchers.IO) {
            val activeEngine = ensureEngineInitialized()
            val promptText = AiResponseParser.buildThemeSearchPrompt(themeQuery)
            val reply = runSingleTurn(activeEngine, promptText, null)
            AiResponseParser.parseThemeExpansionJson(reply)
        }
    }

    private fun ensureEngineInitialized(): Engine {
        val targetFile = modelFileProvider()
            ?: throw IllegalStateException("No .litertlm model file selected")
        require(targetFile.exists()) { "Model file missing: ${targetFile.name}" }

        val existing = engine
        if (existing != null && loadedPath == targetFile.absolutePath && existing.isInitialized()) {
            return existing
        }

        existing?.let { runCatching { it.close() } }
        engine = null
        loadedPath = null

        Engine.setNativeMinLogSeverity(LogSeverity.ERROR)
        val cacheDir = context.cacheDir.absolutePath

        val attempts = buildList {
            if (supportsVision) {
                add(Triple(Backend.GPU(), Backend.GPU(), true))
                add(Triple(Backend.CPU(), Backend.CPU(), true))
            }
            add(Triple(Backend.GPU(), null, false))
            add(Triple(Backend.CPU(), null, false))
        }

        var lastError: Throwable? = null
        for ((mainBackend, visBackend, visEnabled) in attempts) {
            try {
                val cfg = EngineConfig(
                    modelPath = targetFile.absolutePath,
                    backend = mainBackend,
                    visionBackend = visBackend,
                    maxNumTokens = 2048,
                    maxNumImages = if (visEnabled) 1 else null,
                    cacheDir = cacheDir
                )
                val created = Engine(cfg).apply { initialize() }
                engine = created
                loadedPath = targetFile.absolutePath
                activeSupportsVision = visEnabled
                return created
            } catch (t: Throwable) {
                lastError = t
            }
        }

        val sizeMb = targetFile.length() / (1024 * 1024)
        throw IllegalStateException(
            "Unable to load ${targetFile.name} (${sizeMb} MB). File may be incomplete or unsupported: ${lastError?.message}",
            lastError
        )
    }

    private fun runSingleTurn(activeEngine: Engine, prompt: String, pngBytes: ByteArray?): String {
        val convConfig = ConversationConfig(
            systemInstruction = Contents.of("Return strictly valid JSON with no extra prose."),
            samplerConfig = SamplerConfig(topK = 20, topP = 0.9, temperature = 0.1, seed = 0),
            maxOutputToken = 384,
            thinkingConfig = ThinkingConfig(enableThinking = false)
        )
        return activeEngine.createConversation(convConfig).use { conv ->
            val contents = if (activeSupportsVision && pngBytes != null && pngBytes.isNotEmpty()) {
                Contents.of(Content.ImageBytes(pngBytes), Content.Text(prompt))
            } else {
                Contents.of(Content.Text(prompt))
            }
            val msg = conv.sendMessage(contents)
            msg.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
        }
    }

    override fun close() {
        runCatching { engine?.close() }
        engine = null
        loadedPath = null
    }
}
