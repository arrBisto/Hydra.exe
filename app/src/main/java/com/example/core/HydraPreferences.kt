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
    // New Lilith-OS Harness controls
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
    val lastDynamicTabJson: String = ""
)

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
        lastDynamicTabJson = prefs.getString("last_dynamic_tab_json", "") ?: ""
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
            .commit()
        _settings.value = next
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
