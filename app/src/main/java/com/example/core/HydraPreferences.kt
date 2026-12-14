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
    val selectedVoiceModel: String = ""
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
        selectedVoiceModel = prefs.getString("sel_voice_model", "") ?: ""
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
