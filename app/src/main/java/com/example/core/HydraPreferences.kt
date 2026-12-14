package com.example.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class HydraSettings(
    val wizardCompleted: Boolean = false,
    val linkedFolderLabel: String = "Internal App Sandbox (SAF)",
    val defaultOrchestratorSlot: Boolean = true,
    val speculativeDraftSlot: Boolean = true,
    val activeVoiceProfile: String = "af_bella",
    val openTalkSensitivity: Float = 0.65f,
    val stageGuardEnabled: Boolean = true,
    val bigCoreAffinityEnabled: Boolean = true,
    val thermalLimitCelsius: Float = 43.0f,
    val sandboxAirGapEnabled: Boolean = true,
    val telemetryServiceRunning: Boolean = false,
    val githubHandle: String = "Not Connected",
    val selectedOrchestratorModel: String = "",
    val selectedCodingModel: String = "",
    val selectedVoiceModel: String = "",
    // Lilith-OS Harness controls
    val keepAwakeEnabled: Boolean = false,
    val ragAutoInjectEnabled: Boolean = true,
    val reasoningMode: String = "Deep Think",
    val udsSocketName: String = "lilith_brain_uds",
    val autoLaunchBrain: Boolean = false,
    val selectedCloudProvider: String = "Gemini (Firebase)",
    val openRouterFailoverEnabled: Boolean = true,
    val avatarFolderUri: String = "",
    val avatarFolderLabel: String = "No 3D Folder Linked",
    val selectedAvatarUri: String = "",
    val selectedAvatarName: String = "",
    val avatarLoadPending: Boolean = false,
    val modelLoadPending: Boolean = false,
    val lastDynamicTabJson: String = "",
    // Enhanced Voice & Neural TTS settings
    val ttsEngineMode: String = TTS_ENGINE_AUTO,
    val openAiTtsVoice: String = "nova",
    val elevenLabsVoiceId: String = "21m00Tcm4TlvDq8ikWAM",
    val androidVoiceName: String = "",
    val ttsStreamingEnabled: Boolean = true,
    val ttsSpeedScale: Float = 1.0f,
    val ttsPitchScale: Float = 1.0f,
    val autoResumeListening: Boolean = false,
    // Speed, Efficiency & Token Budget settings
    val streamThrottleMs: Int = 50,
    val historyMessageLimit: Int = 10,
    val trimHistoryCodeBlocks: Boolean = true,
    val autoFailoverOnRateLimit: Boolean = true,
    val aiToolAccessEnabled: Boolean = true,
    // Avatar & Display customization
    val avatarFallbackStyle: String = "Portrait",
    val avatarScanlinesEnabled: Boolean = true,
    val avatarLipSyncIntensity: Float = 1.0f,
    val avatarBreathingEnabled: Boolean = true,
    val avatarEyeGlowEnabled: Boolean = true,
    val avatarShowEqualizer: Boolean = true,
    val chatFontScale: Float = 1.0f,
    val reduceMotionEnabled: Boolean = false
) {
    companion object {
        const val TTS_ENGINE_AUTO = "Auto (Neural)"
        const val TTS_ENGINE_DEVICE = "Device Neural"
        const val TTS_ENGINE_OPENAI = "OpenAI TTS"
        const val TTS_ENGINE_ELEVENLABS = "ElevenLabs"

        val ttsEngineOptions = listOf(
            TTS_ENGINE_AUTO,
            TTS_ENGINE_DEVICE,
            TTS_ENGINE_OPENAI,
            TTS_ENGINE_ELEVENLABS
        )

        val openAiVoices = listOf("nova", "alloy", "shimmer", "echo", "fable", "onyx")
    }
}

class HydraPreferences(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<HydraSettings> = _settings.asStateFlow()

    private fun loadSettings(): HydraSettings = HydraSettings(
        wizardCompleted = prefs.getBoolean("wizard_completed", false),
        linkedFolderLabel = prefs.getString("linked_folder", "Internal App Sandbox (SAF)") ?: "Internal App Sandbox (SAF)",
        defaultOrchestratorSlot = prefs.getBoolean("default_3b", true),
        speculativeDraftSlot = prefs.getBoolean("speculative_05b", true),
        activeVoiceProfile = prefs.getString("voice_profile", "af_bella") ?: "af_bella",
        openTalkSensitivity = prefs.getFloat("opentalk_sens", 0.65f),
        stageGuardEnabled = prefs.getBoolean("stage_guard", true),
        bigCoreAffinityEnabled = prefs.getBoolean("big_core_pin", true),
        thermalLimitCelsius = prefs.getFloat("thermal_limit", 43.0f),
        sandboxAirGapEnabled = prefs.getBoolean("sandbox_airgap", true),
        telemetryServiceRunning = prefs.getBoolean("fgs_running", false),
        githubHandle = prefs.getString("github_handle", "Not Connected") ?: "Not Connected",
        selectedOrchestratorModel = prefs.getString("sel_orch_model", "") ?: "",
        selectedCodingModel = prefs.getString("sel_code_model", "") ?: "",
        selectedVoiceModel = prefs.getString("sel_voice_model", "") ?: "",
        keepAwakeEnabled = prefs.getBoolean("keep_awake", false),
        ragAutoInjectEnabled = prefs.getBoolean("rag_auto_inject", true),
        reasoningMode = prefs.getString("reasoning_mode", "Deep Think") ?: "Deep Think",
        udsSocketName = prefs.getString("uds_socket_name", "lilith_brain_uds") ?: "lilith_brain_uds",
        autoLaunchBrain = prefs.getBoolean("auto_launch_brain", false),
        selectedCloudProvider = prefs.getString("sel_cloud_provider", "Gemini (Firebase)") ?: "Gemini (Firebase)",
        openRouterFailoverEnabled = prefs.getBoolean("openrouter_failover", true),
        avatarFolderUri = prefs.getString("avatar_folder_uri", "") ?: "",
        avatarFolderLabel = prefs.getString("avatar_folder_label", "No 3D Folder Linked") ?: "No 3D Folder Linked",
        selectedAvatarUri = prefs.getString("sel_avatar_uri", "") ?: "",
        selectedAvatarName = prefs.getString("sel_avatar_name", "") ?: "",
        avatarLoadPending = prefs.getBoolean("avatar_load_pending", false),
        modelLoadPending = prefs.getBoolean("model_load_pending", false),
        lastDynamicTabJson = prefs.getString("last_dynamic_tab_json", "") ?: "",
        ttsEngineMode = prefs.getString("tts_engine_mode", HydraSettings.TTS_ENGINE_AUTO) ?: HydraSettings.TTS_ENGINE_AUTO,
        openAiTtsVoice = prefs.getString("openai_tts_voice", "nova") ?: "nova",
        elevenLabsVoiceId = prefs.getString("elevenlabs_voice_id", "21m00Tcm4TlvDq8ikWAM") ?: "21m00Tcm4TlvDq8ikWAM",
        androidVoiceName = prefs.getString("android_voice_name", "") ?: "",
        ttsStreamingEnabled = prefs.getBoolean("tts_streaming_enabled", true),
        ttsSpeedScale = prefs.getFloat("tts_speed_scale", 1.0f),
        ttsPitchScale = prefs.getFloat("tts_pitch_scale", 1.0f),
        autoResumeListening = prefs.getBoolean("auto_resume_listening", false),
        streamThrottleMs = prefs.getInt("stream_throttle_ms", 50),
        historyMessageLimit = prefs.getInt("history_msg_limit", 10),
        trimHistoryCodeBlocks = prefs.getBoolean("trim_history_code", true),
        autoFailoverOnRateLimit = prefs.getBoolean("auto_failover_ratelimit", true),
        aiToolAccessEnabled = prefs.getBoolean("ai_tool_access_enabled", true),
        avatarFallbackStyle = prefs.getString("avatar_fallback_style", "Portrait") ?: "Portrait",
        avatarScanlinesEnabled = prefs.getBoolean("avatar_scanlines", true),
        avatarLipSyncIntensity = prefs.getFloat("avatar_lipsync_intensity", 1.0f),
        avatarBreathingEnabled = prefs.getBoolean("avatar_breathing", true),
        avatarEyeGlowEnabled = prefs.getBoolean("avatar_eye_glow", true),
        avatarShowEqualizer = prefs.getBoolean("avatar_show_eq", true),
        chatFontScale = prefs.getFloat("chat_font_scale", 1.0f),
        reduceMotionEnabled = prefs.getBoolean("reduce_motion", false)
    )

    fun update(transform: (HydraSettings) -> HydraSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean("wizard_completed", next.wizardCompleted)
            .putString("linked_folder", next.linkedFolderLabel)
            .putBoolean("default_3b", next.defaultOrchestratorSlot)
            .putBoolean("speculative_05b", next.speculativeDraftSlot)
            .putString("voice_profile", next.activeVoiceProfile)
            .putFloat("opentalk_sens", next.openTalkSensitivity)
            .putBoolean("stage_guard", next.stageGuardEnabled)
            .putBoolean("big_core_pin", next.bigCoreAffinityEnabled)
            .putFloat("thermal_limit", next.thermalLimitCelsius)
            .putBoolean("sandbox_airgap", next.sandboxAirGapEnabled)
            .putBoolean("fgs_running", next.telemetryServiceRunning)
            .putString("github_handle", next.githubHandle)
            .putString("sel_orch_model", next.selectedOrchestratorModel)
            .putString("sel_code_model", next.selectedCodingModel)
            .putString("sel_voice_model", next.selectedVoiceModel)
            .putBoolean("keep_awake", next.keepAwakeEnabled)
            .putBoolean("rag_auto_inject", next.ragAutoInjectEnabled)
            .putString("reasoning_mode", next.reasoningMode)
            .putString("uds_socket_name", next.udsSocketName)
            .putBoolean("auto_launch_brain", next.autoLaunchBrain)
            .putString("sel_cloud_provider", next.selectedCloudProvider)
            .putBoolean("openrouter_failover", next.openRouterFailoverEnabled)
            .putString("avatar_folder_uri", next.avatarFolderUri)
            .putString("avatar_folder_label", next.avatarFolderLabel)
            .putString("sel_avatar_uri", next.selectedAvatarUri)
            .putString("sel_avatar_name", next.selectedAvatarName)
            .putBoolean("avatar_load_pending", next.avatarLoadPending)
            .putBoolean("model_load_pending", next.modelLoadPending)
            .putString("last_dynamic_tab_json", next.lastDynamicTabJson)
            .putString("tts_engine_mode", next.ttsEngineMode)
            .putString("openai_tts_voice", next.openAiTtsVoice)
            .putString("elevenlabs_voice_id", next.elevenLabsVoiceId)
            .putString("android_voice_name", next.androidVoiceName)
            .putBoolean("tts_streaming_enabled", next.ttsStreamingEnabled)
            .putFloat("tts_speed_scale", next.ttsSpeedScale)
            .putFloat("tts_pitch_scale", next.ttsPitchScale)
            .putBoolean("auto_resume_listening", next.autoResumeListening)
            .putInt("stream_throttle_ms", next.streamThrottleMs)
            .putInt("history_msg_limit", next.historyMessageLimit)
            .putBoolean("trim_history_code", next.trimHistoryCodeBlocks)
            .putBoolean("auto_failover_ratelimit", next.autoFailoverOnRateLimit)
            .putBoolean("ai_tool_access_enabled", next.aiToolAccessEnabled)
            .putString("avatar_fallback_style", next.avatarFallbackStyle)
            .putBoolean("avatar_scanlines", next.avatarScanlinesEnabled)
            .putFloat("avatar_lipsync_intensity", next.avatarLipSyncIntensity)
            .putBoolean("avatar_breathing", next.avatarBreathingEnabled)
            .putBoolean("avatar_eye_glow", next.avatarEyeGlowEnabled)
            .putBoolean("avatar_show_eq", next.avatarShowEqualizer)
            .putFloat("chat_font_scale", next.chatFontScale)
            .putBoolean("reduce_motion", next.reduceMotionEnabled)
            .commit()
        _settings.value = next
    }

    fun resetCustomizableDefaults() {
        val current = _settings.value
        update {
            HydraSettings(
                wizardCompleted = current.wizardCompleted,
                linkedFolderLabel = current.linkedFolderLabel,
                githubHandle = current.githubHandle,
                selectedOrchestratorModel = current.selectedOrchestratorModel,
                selectedCodingModel = current.selectedCodingModel,
                selectedVoiceModel = current.selectedVoiceModel,
                avatarFolderUri = current.avatarFolderUri,
                avatarFolderLabel = current.avatarFolderLabel,
                selectedAvatarUri = current.selectedAvatarUri,
                selectedAvatarName = current.selectedAvatarName,
                lastDynamicTabJson = current.lastDynamicTabJson
            )
        }
    }

    /**
     * Checks whether the previous launch finished its 10-second boot_clean window.
     * Returns true if a previous unclean shutdown was detected.
     */
    fun checkAndMarkBootStart(): Boolean {
        val wasClean = prefs.getBoolean(KEY_BOOT_CLEAN, true)
        prefs.edit().putBoolean(KEY_BOOT_CLEAN, false).commit()
        return !wasClean
    }

    fun markBootClean() {
        prefs.edit().putBoolean(KEY_BOOT_CLEAN, true).commit()
    }

    companion object {
        private const val PREFS_NAME = "hydra_preferences"
        private const val KEY_BOOT_CLEAN = "boot_clean"
    }
}
