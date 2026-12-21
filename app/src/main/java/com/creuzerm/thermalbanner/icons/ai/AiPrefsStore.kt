package com.creuzerm.thermalbanner.icons.ai

import android.content.Context

data class AiSettingsState(
    val mode: AiBackendMode = AiBackendMode.OFF,
    val selectedModelFileName: String? = null,
    val autoInspectOnFetch: Boolean = true,
    val lanConfig: LanVisionConfig = LanVisionConfig()
)

class AiPrefsStore(context: Context) {
    private val prefs = context.getSharedPreferences("companion_ai_prefs", Context.MODE_PRIVATE)

    fun load(): AiSettingsState {
        val modeName = prefs.getString(KEY_MODE, AiBackendMode.OFF.name)
        val mode = AiBackendMode.entries.firstOrNull { it.name == modeName } ?: AiBackendMode.OFF
        val apiName = prefs.getString(KEY_LAN_API, LanApiType.OLLAMA.name)
        val apiType = LanApiType.entries.firstOrNull { it.name == apiName } ?: LanApiType.OLLAMA

        return AiSettingsState(
            mode = mode,
            selectedModelFileName = prefs.getString(KEY_MODEL_FILE, null),
            autoInspectOnFetch = prefs.getBoolean(KEY_AUTO_INSPECT, true),
            lanConfig = LanVisionConfig(
                enabled = prefs.getBoolean(KEY_LAN_ENABLED, false),
                baseUrl = prefs.getString(KEY_LAN_URL, "").orEmpty(),
                apiType = apiType,
                modelName = prefs.getString(KEY_LAN_MODEL, "").orEmpty(),
                apiKey = prefs.getString(KEY_LAN_KEY, "").orEmpty()
            )
        )
    }

    fun save(state: AiSettingsState) {
        prefs.edit()
            .putString(KEY_MODE, state.mode.name)
            .putString(KEY_MODEL_FILE, state.selectedModelFileName)
            .putBoolean(KEY_AUTO_INSPECT, state.autoInspectOnFetch)
            .putBoolean(KEY_LAN_ENABLED, state.lanConfig.enabled)
            .putString(KEY_LAN_URL, state.lanConfig.baseUrl)
            .putString(KEY_LAN_API, state.lanConfig.apiType.name)
            .putString(KEY_LAN_MODEL, state.lanConfig.modelName)
            .putString(KEY_LAN_KEY, state.lanConfig.apiKey)
            .apply()
    }

    companion object {
        private const val KEY_MODE = "ai_mode"
        private const val KEY_MODEL_FILE = "selected_model_file"
        private const val KEY_AUTO_INSPECT = "auto_inspect_on_fetch"
        private const val KEY_LAN_ENABLED = "lan_enabled"
        private const val KEY_LAN_URL = "lan_base_url"
        private const val KEY_LAN_API = "lan_api_type"
        private const val KEY_LAN_MODEL = "lan_model_name"
        private const val KEY_LAN_KEY = "lan_api_key"
    }
}
