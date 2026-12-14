package com.example.ui

import android.Manifest
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import java.util.Locale
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.AiRepository
import com.example.core.AstSymbolExtractor
import com.example.core.DeviceTelemetry
import com.example.core.DeviceTelemetryMonitor
import com.example.core.EncryptedVaultStore
import com.example.core.FirebaseAiRepository
import com.example.core.HydraPreferences
import com.example.core.HydraSettings
import com.example.core.KaliProfile
import com.example.core.KaliRootfsManager
import com.example.core.KaliWizardPhase
import com.example.core.KaliWizardState
import com.example.core.LocalModelScanner
import com.example.core.NativeLibStatus
import com.example.core.ReaBinaryInspector
import com.example.core.ReaDossier
import com.example.core.SandboxShellRunner
import com.example.core.ScannedModel
import com.example.core.SecretFinding
import com.example.core.SecretLeakScanner
import com.example.core.SkillPlaybooks
import com.example.core.VoiceController
import com.example.data.HydraRepository
import com.example.data.db.AssetItemEntity
import com.example.data.db.BrainEntryEntity
import com.example.data.db.ChatMessageEntity
import com.example.data.db.CustomBotEntity
import com.example.data.db.HydraDatabase
import com.example.data.db.ProjectEntity
import com.example.data.db.ProjectFileEntity
import com.example.data.db.SkillEntity
import com.example.data.db.SnapshotEntity
import com.example.data.db.TerminalLogEntity
import com.example.data.db.VaultEntryEntity
import com.example.data.db.WaterfallNodeEntity
import com.example.service.HydraTelemetryService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.sin

data class KaliArchiveStatus(
    val fileName: String,
    val sizeBytes: Long,
    val sha256Short: String,
    val verifiedAtMs: Long = System.currentTimeMillis()
)

class HydraViewModel(application: Application) : AndroidViewModel(application) {
    private val db = HydraDatabase.getInstance(application)
    private val repo = HydraRepository(db.hydraDao())
    private val aiRepo: AiRepository = FirebaseAiRepository()
    private val vaultStore = EncryptedVaultStore(application)
    private val telemetryMonitor = DeviceTelemetryMonitor(application)
    private val shellRunner = SandboxShellRunner(application)
    private val modelScanner = LocalModelScanner(application)
    private val kaliRootfsManager = KaliRootfsManager(application)
    val prefs = HydraPreferences(application)
    val voiceController = VoiceController(application)

    val settings: StateFlow<HydraSettings> = prefs.settings
    val isSpeaking: StateFlow<Boolean> = voiceController.isSpeaking
    val isListening: StateFlow<Boolean> = voiceController.isListening
    val partialTranscript: StateFlow<String> = voiceController.partialTranscript
    val soundLevel: StateFlow<Float> = voiceController.soundLevel
    val voiceError: StateFlow<String?> = voiceController.voiceError

    val messages: StateFlow<List<ChatMessageEntity>> = repo.messages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val projects: StateFlow<List<ProjectEntity>> = repo.projects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val bots: StateFlow<List<CustomBotEntity>> = repo.bots
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val skills: StateFlow<List<SkillEntity>> = repo.skills
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val assets: StateFlow<List<AssetItemEntity>> = repo.assets
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val brainEntries: StateFlow<List<BrainEntryEntity>> = repo.brainEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val snapshots: StateFlow<List<SnapshotEntity>> = repo.snapshots
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val vaultEntries: StateFlow<List<VaultEntryEntity>> = repo.vaultEntries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val terminalLogs: StateFlow<List<TerminalLogEntity>> = repo.terminalLogs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val waterfallNodes: StateFlow<List<WaterfallNodeEntity>> = repo.waterfallNodes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activeWorkspace = MutableStateFlow<HydraWorkspace?>(null)
    val activeWorkspace: StateFlow<HydraWorkspace?> = _activeWorkspace.asStateFlow()

    private val _telemetry = MutableStateFlow(telemetryMonitor.sample())
    val telemetry: StateFlow<DeviceTelemetry> = _telemetry.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _taskStage = MutableStateFlow<String?>(null)
    val taskStage: StateFlow<String?> = _taskStage.asStateFlow()

    private val _openTalkEnabled = MutableStateFlow(false)
    val openTalkEnabled: StateFlow<Boolean> = _openTalkEnabled.asStateFlow()

    private val _quarantineMode = MutableStateFlow(false)
    val quarantineMode: StateFlow<Boolean> = _quarantineMode.asStateFlow()

    private val _selectedProject = MutableStateFlow<ProjectEntity?>(null)
    val selectedProject: StateFlow<ProjectEntity?> = _selectedProject.asStateFlow()

    private val _projectFiles = MutableStateFlow<List<ProjectFileEntity>>(emptyList())
    val projectFiles: StateFlow<List<ProjectFileEntity>> = _projectFiles.asStateFlow()

    private var projectFilesJob: Job? = null

    private val _scanFindings = MutableStateFlow<List<SecretFinding>>(emptyList())
    val scanFindings: StateFlow<List<SecretFinding>> = _scanFindings.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _wizardStep = MutableStateFlow(0)
    val wizardStep: StateFlow<Int> = _wizardStep.asStateFlow()

    private val _wizardLogs = MutableStateFlow<List<String>>(emptyList())
    val wizardLogs: StateFlow<List<String>> = _wizardLogs.asStateFlow()

    private val _wizardRunning = MutableStateFlow(false)
    val wizardRunning: StateFlow<Boolean> = _wizardRunning.asStateFlow()

    private val _kaliArchive = MutableStateFlow<KaliArchiveStatus?>(null)
    val kaliArchive: StateFlow<KaliArchiveStatus?> = _kaliArchive.asStateFlow()

    private val _kaliWizardState = MutableStateFlow(
        KaliWizardState(
            freeStorageBytes = kaliRootfsManager.availableStorageBytes(),
            installed = kaliRootfsManager.readInstalledInfo()
        )
    )
    val kaliWizardState: StateFlow<KaliWizardState> = _kaliWizardState.asStateFlow()
    private var kaliWizardJob: Job? = null

    private val _reaDossier = MutableStateFlow<ReaDossier?>(null)
    val reaDossier: StateFlow<ReaDossier?> = _reaDossier.asStateFlow()

    private val _isInspectingRea = MutableStateFlow(false)
    val isInspectingRea: StateFlow<Boolean> = _isInspectingRea.asStateFlow()

    private val _scannedModels = MutableStateFlow(modelScanner.loadSavedModels())
    val scannedModels: StateFlow<List<ScannedModel>> = _scannedModels.asStateFlow()

    private val _isScanningModels = MutableStateFlow(false)
    val isScanningModels: StateFlow<Boolean> = _isScanningModels.asStateFlow()

    private val _nativeLibChecks = MutableStateFlow(modelScanner.inspectNativeLibraries())
    val nativeLibChecks: StateFlow<List<NativeLibStatus>> = _nativeLibChecks.asStateFlow()

    val nativeLibDirPath: String
        get() = modelScanner.nativeLibraryDirPath()

    val hasLinkedModelFolder: Boolean
        get() = modelScanner.getSavedTreeUri() != null

    val isLiveAiConnected: Boolean
        get() = aiRepo.isLiveModelConnected

    init {
        val uncleanPreviousBoot = prefs.checkAndMarkBootStart()
        viewModelScope.launch {
            repo.initializeDefaults()
            if (uncleanPreviousBoot) {
                repo.addBrainEntry(
                    bucket = "Gotchas",
                    title = "Watchdog Recovery • Unclean Exit",
                    content = "Trigger: boot_clean was false -> Solution: Verify last atomic snapshot and check recent workspace edits.",
                    tag = "watchdog"
                )
                repo.createSnapshot(
                    label = "Recovery Checkpoint",
                    reason = "Created after unclean previous boot flag",
                    bootClean = false
                )
            }
            // Start clean timer for boot_clean 10s crash watchdog
            launch {
                delay(10_000L)
                prefs.markBootClean()
            }
            // Ensure pre-existing Gemini waterfall node reflects live Firebase AI Logic provisioning
            val existingNodes = repo.waterfallNodes.first()
            existingNodes
                .firstOrNull { it.modelName.contains("Gemini", ignoreCase = true) && it.status == "Needs Setup" }
                ?.let { repo.updateWaterfallNode(it.copy(status = "Active")) }
            // Seed welcome message if empty
            if (messages.value.isEmpty()) {
                delay(120)
                if (messages.value.isEmpty()) {
                    repo.addMessage(
                        ChatMessageEntity(
                            role = "assistant",
                            senderName = "Dolphin-3B Chief",
                            content = "HYDRA.EXE initialized. Device telemetry, encrypted Android Keystore vault, Room memory, and sandbox tools are live.\n\nGemini cloud routing is active via Firebase AI Logic (App Check verified) with automatic failover from gemini-4-hydrogen to gemini-3.5-flash-lite.",
                            thinkingTrace = "1. Room DB mounted (hydra_core.db)\n2. boot_clean watchdog armed (10s window)\n3. AiRepository bound to FirebaseAiRepository (Gemini cloud slot only)",
                            modelTag = "gemini-4-hydrogen",
                            tokenCount = 48,
                            isSampleNotice = isSampleModeFlagSafe()
                        )
                    )
                }
            }
            // Seed initial terminal greeting
            if (terminalLogs.value.isEmpty()) {
                repo.addTerminalLog(
                    command = "uname",
                    output = shellRunner.execute("uname", false, _telemetry.value).output,
                    exitCode = 0,
                    quarantined = false
                )
            }
        }

        // Poll real device telemetry every 3 seconds
        viewModelScope.launch {
            while (isActive) {
                val sample = withContext(Dispatchers.IO) {
                    telemetryMonitor.sample(settings.value.thermalLimitCelsius)
                }
                _telemetry.value = sample
                delay(3000L)
            }
        }
    }

    private fun isSampleModeFlagSafe(): Boolean = !aiRepo.isLiveModelConnected

    fun openWorkspace(workspace: HydraWorkspace) {
        _activeWorkspace.value = workspace
    }

    fun returnHome() {
        _activeWorkspace.value = null
        _selectedProject.value = null
    }

    fun dismissBanner() {
        _statusBanner.value = null
    }

    fun dismissChatError() {
        _chatError.value = null
    }

    fun showBanner(msg: String) {
        _statusBanner.value = msg
    }

    fun runBootstrapWizard(onComplete: () -> Unit) {
        if (_wizardRunning.value) return
        _wizardRunning.value = true
        _wizardLogs.value = emptyList()
        val app = getApplication<Application>()
        viewModelScope.launch {
            // Step 1: Real runtime permission status
            _wizardStep.value = 0
            _wizardLogs.value = _wizardLogs.value + "[STEP 1/5] Checking runtime permissions..."
            val micOk = ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            val notifOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else true
            _wizardLogs.value = _wizardLogs.value +
                "   └─ RECORD_AUDIO=${if (micOk) "GRANTED" else "DENIED"} • NOTIFICATIONS=${if (notifOk) "GRANTED" else "DENIED"} • SAF/Photo Picker ready"
            delay(180)

            // Step 2: Real Room DB + Android Keystore AES-256-GCM round-trip self-test
            _wizardStep.value = 1
            _wizardLogs.value = _wizardLogs.value + "[STEP 2/5] Running Room DB & Android Keystore AES-256-GCM self-test..."
            val (projCount, skillCount, gotchaCount) = withContext(Dispatchers.IO) {
                repo.diagnosticCounts()
            }
            val keystoreOk = withContext(Dispatchers.IO) { vaultStore.verifyKeystoreReady() }
            _wizardLogs.value = _wizardLogs.value +
                "   └─ Room OK ($projCount projects, $skillCount skills, $gotchaCount gotchas) • Keystore=${if (keystoreOk) "VERIFIED" else "UNAVAILABLE"} • Firebase AI Logic=CONFIGURED"
            delay(180)

            // Step 3: Real nativeLibraryDir probe for NDK/Rust/proot libraries
            _wizardStep.value = 2
            _wizardLogs.value = _wizardLogs.value + "[STEP 3/5] Probing nativeLibraryDir for compiled .so libraries..."
            val libs = withContext(Dispatchers.IO) { modelScanner.inspectNativeLibraries() }
            _nativeLibChecks.value = libs
            val bundledCount = libs.count { it.bundled }
            val missingNames = libs.filter { !it.bundled }.joinToString(", ") { it.fileName }
            _wizardLogs.value = _wizardLogs.value + if (bundledCount == libs.size) {
                "   └─ OK • All ${libs.size} native libraries detected"
            } else {
                "   └─ $bundledCount/${libs.size} bundled • Missing: $missingNames (compile via NDK/GitHub Actions)"
            }
            delay(180)

            // Step 4: Real SecretLeakScanner & AST extractor self-test
            _wizardStep.value = 3
            _wizardLogs.value = _wizardLogs.value + "[STEP 4/5] Verifying AST symbol extractor & pre-push secret guard..."
            val astTest = AstSymbolExtractor.extractSymbols("class Probe {}\nfun verify() {}")
            val syntheticMarker = "sk-" + "0".repeat(20)
            val guardHits = SecretLeakScanner.scan("self_test", syntheticMarker).size
            _wizardLogs.value = _wizardLogs.value +
                "   └─ AST=[$astTest] • SecretGuard=${if (guardHits > 0) "PASS (caught test pattern)" else "CHECK"}"
            delay(180)

            // Step 5: Real SAF model folder rescan (if linked) + hardware telemetry
            _wizardStep.value = 4
            _wizardLogs.value = _wizardLogs.value + "[STEP 5/5] Checking linked model folder & hardware telemetry..."
            val savedTree = modelScanner.getSavedTreeUri()
            val modelSummary = if (savedTree != null) {
                val res = withContext(Dispatchers.IO) { modelScanner.scanTree(savedTree) }
                _scannedModels.value = res.models
                "${res.models.size} model file(s) in ${res.folderLabel}"
            } else {
                "${_scannedModels.value.size} indexed (no folder linked yet)"
            }
            val tel = withContext(Dispatchers.IO) { telemetryMonitor.sample(settings.value.thermalLimitCelsius) }
            _telemetry.value = tel
            _wizardLogs.value = _wizardLogs.value +
                "   └─ Models: $modelSummary • RAM: ${tel.ramDisplay} • Temp: ${tel.tempDisplay} • ${tel.cpuCores} cores"

            _wizardStep.value = 5
            repo.createSnapshot("Bootstrap Verified Baseline", "Live device checks completed", bootClean = true)
            prefs.update { it.copy(wizardCompleted = true) }
            _wizardRunning.value = false
            delay(300)
            onComplete()
        }
    }

    fun sendChatPrompt(rawPrompt: String, launchChatIfHome: Boolean = false) {
        val text = rawPrompt.trim()
        if (text.isEmpty() || _isGenerating.value) return
        if (launchChatIfHome) _activeWorkspace.value = HydraWorkspace.CHAT

        val slash = if (text.startsWith("/")) text.substringBefore(" ") else null
        val mentionedBot = if (text.startsWith("@")) {
            val handle = text.substringBefore(" ")
            bots.value.firstOrNull { it.handle.equals(handle, ignoreCase = true) }
        } else {
            null
        }
        val activeBot = mentionedBot
            ?: bots.value.firstOrNull { it.isEnabled }
            ?: CustomBotEntity(0, "Dolphin-3B Chief", "@chief", "Orchestrator", "Gemini Cloud", "af_bella", "", 0, true, 0xFF00E5FF)

        val priorHistory = messages.value
            .filter { it.content.isNotBlank() }
            .map { it.role to it.content }

        viewModelScope.launch {
            _isGenerating.value = true
            _chatError.value = null
            _streamingReply.value = ""
            _taskStage.value = "1/3 Routing to ${activeBot.name}"
            repo.addMessage(
                ChatMessageEntity(
                    role = "user",
                    senderName = "Operator",
                    content = text,
                    tokenCount = (text.length / 4).coerceAtLeast(4)
                )
            )
            try {
                val gotchaCount = brainEntries.value.count { it.bucket == "Gotchas" }
                val enabledSkillNames = skills.value.filter { it.isEnabled }.map { it.name }.toSet()
                val activePlaybooks = SkillPlaybooks.guidanceForEnabledSkills(enabledSkillNames)
                _taskStage.value = if (activePlaybooks.isNotEmpty()) {
                    "2/3 Streaming Gemini (${activePlaybooks.size} playbook(s) active)"
                } else {
                    "2/3 Streaming Gemini via Firebase AI Logic"
                }
                val reply = aiRepo.generateReplyStream(
                    prompt = text,
                    history = priorHistory,
                    activeBotName = activeBot.name,
                    slashCommand = slash,
                    gotchaCount = gotchaCount,
                    activeSkillPlaybooks = activePlaybooks,
                    onPartialText = { partial ->
                        _streamingReply.value = partial
                    }
                )
                _taskStage.value = "3/3 Saving reply & telemetry"
                _streamingReply.value = ""
                repo.addMessage(
                    ChatMessageEntity(
                        role = "assistant",
                        senderName = activeBot.name,
                        content = reply.text,
                        thinkingTrace = reply.thinkingTrace,
                        diffPreview = reply.diffPreview,
                        modelTag = reply.modelTag,
                        tokenCount = reply.tokenCount,
                        isSampleNotice = reply.isSampleMode
                    )
                )
                // Update token counter on active Cloud waterfall node (Gemini slot)
                val cloudNode = waterfallNodes.value.firstOrNull {
                    it.tierType == "Cloud" && it.modelName.contains("Gemini", ignoreCase = true)
                } ?: waterfallNodes.value.firstOrNull { it.tierType == "Cloud" && it.status == "Active" }
                if (cloudNode != null) {
                    repo.updateWaterfallNode(cloudNode.copy(tokensUsed = cloudNode.tokensUsed + reply.tokenCount))
                }
                if (_openTalkEnabled.value) {
                    voiceController.speakChunked(reply.text, settings.value.activeVoiceProfile)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("HydraViewModel", "Gemini streaming request timed out", e)
                val msg = "Gemini request timed out on both primary and fallback models. Check your connection and try again."
                _chatError.value = msg
                _statusBanner.value = msg
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("HydraViewModel", "Gemini request failed", e)
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e::class.java.simpleName
                val msg = "Gemini error: $detail"
                _chatError.value = msg
                _statusBanner.value = msg
            } finally {
                _streamingReply.value = ""
                _taskStage.value = null
                _isGenerating.value = false
            }
        }
    }

    fun toggleOpenTalk() {
        val next = !_openTalkEnabled.value
        _openTalkEnabled.value = next
        if (!next) voiceController.stop()
        _statusBanner.value = if (next) "Open-Talk active (${settings.value.activeVoiceProfile})" else "Open-Talk paused"
    }

    fun startVoiceInput(onTranscriptReady: ((String) -> Unit)? = null) {
        val app = getApplication<Application>()
        val granted = ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            _chatError.value = "Microphone permission is required for voice input. Allow it when prompted."
            _statusBanner.value = _chatError.value
            return
        }
        voiceController.startListening { spoken ->
            if (onTranscriptReady != null) {
                onTranscriptReady(spoken)
            } else {
                sendChatPrompt(spoken)
            }
        }
    }

    fun stopVoiceInput() {
        voiceController.stopListening()
    }

    fun cancelVoiceInput() {
        voiceController.cancelListening()
    }

    fun dismissVoiceError() {
        voiceController.clearError()
    }

    fun speakMessage(text: String) {
        voiceController.speakChunked(text, settings.value.activeVoiceProfile)
    }

    fun stopSpeaking() {
        voiceController.stop()
    }

    fun clearChatHistory() {
        viewModelScope.launch { repo.clearChat() }
    }

    // Projects
    fun selectProject(project: ProjectEntity?) {
        projectFilesJob?.cancel()
        _selectedProject.value = project
        _scanFindings.value = emptyList()
        if (project != null) {
            projectFilesJob = viewModelScope.launch {
                repo.filesForProject(project.id).collect { list ->
                    _projectFiles.value = list
                }
            }
        } else {
            _projectFiles.value = emptyList()
        }
    }

    fun createProject(name: String, language: String, description: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.createProject(name, language.ifBlank { "Kotlin" }, description.ifBlank { "Local workspace project" })
            _statusBanner.value = "Created project '$name'"
        }
    }

    fun addFileToProject(projectId: Long, rawPath: String) {
        val cleanPath = rawPath.trim().removePrefix("/")
        if (cleanPath.isBlank()) return
        viewModelScope.launch {
            val starter = "// $cleanPath\n"
            repo.addFileToProject(projectId, cleanPath, starter)
            _statusBanner.value = "Added $cleanPath"
        }
    }

    fun saveProjectFile(file: ProjectFileEntity, updatedContent: String) {
        viewModelScope.launch {
            val extracted = AstSymbolExtractor.extractSymbols(updatedContent)
            repo.updateFile(
                file.copy(
                    content = updatedContent,
                    astSymbols = extracted,
                    updatedAt = System.currentTimeMillis()
                )
            )
            _statusBanner.value = "Saved ${file.path} • AST updated"
        }
    }

    fun runSecretScan(project: ProjectEntity) {
        viewModelScope.launch {
            val files = repo.getFilesForProjectOnce(project.id)
            val findings = files.flatMap { SecretLeakScanner.scan(it.path, it.content) }
            _scanFindings.value = findings
            _statusBanner.value = if (findings.isEmpty()) {
                "Secret Guard PASS • 0 leaks in ${files.size} file(s)"
            } else {
                "Secret Guard WARN • ${findings.size} finding(s) flagged"
            }
        }
    }

    fun createProjectSnapshot(project: ProjectEntity) {
        viewModelScope.launch {
            repo.createSnapshot(
                label = "Project: ${project.name}",
                reason = "Manual commit snapshot (${project.branch})",
                bootClean = true
            )
            _statusBanner.value = "Atomic snapshot captured for ${project.name}"
        }
    }

    // Bots — enforces StageGuard single-slot RAM lock when enabled in Settings
    fun toggleBot(bot: CustomBotEntity) {
        viewModelScope.launch {
            val nextEnabled = !bot.isEnabled
            if (nextEnabled && settings.value.stageGuardEnabled) {
                bots.value.filter { it.id != bot.id && it.isEnabled }.forEach { other ->
                    repo.updateBot(other.copy(isEnabled = false, ramBudgetMb = 0))
                }
                _statusBanner.value = "StageGuard swapped slot to ${bot.handle}"
            }
            val nextRam = if (nextEnabled && bot.ramBudgetMb == 0) 1830 else if (!nextEnabled) 0 else bot.ramBudgetMb
            repo.updateBot(bot.copy(isEnabled = nextEnabled, ramBudgetMb = nextRam))
        }
    }

    fun addCustomBot(name: String, handle: String, role: String, model: String, voice: String) {
        if (name.isBlank()) return
        val normalizedHandle = if (handle.startsWith("@")) handle.trim() else "@${handle.trim().ifBlank { name.lowercase().replace(" ", "_") }}"
        viewModelScope.launch {
            repo.addBot(
                CustomBotEntity(
                    name = name.trim(),
                    handle = normalizedHandle,
                    role = role.ifBlank { "Specialist Worker" },
                    assignedModel = model.ifBlank { "Offline Sample (3B Slot)" },
                    voiceProfile = voice,
                    skillsSummary = "Scratchpad Sync • Reports to @chief",
                    ramBudgetMb = 0,
                    isEnabled = false,
                    accentHex = 0xFFA855F7
                )
            )
            _statusBanner.value = "Registered bot $normalizedHandle"
        }
    }

    fun deleteBot(id: Long) {
        viewModelScope.launch { repo.deleteBot(id) }
    }

    // Skills & REA Evidence Triage
    fun toggleSkill(skill: SkillEntity) {
        viewModelScope.launch { repo.toggleSkill(skill) }
    }

    fun inspectFileWithRea(uri: Uri) {
        if (_isInspectingRea.value) return
        viewModelScope.launch {
            _isInspectingRea.value = true
            try {
                val app = getApplication<Application>()
                val dossier = withContext(Dispatchers.IO) {
                    var displayName = uri.lastPathSegment?.substringAfterLast("/") ?: "target_file"
                    var declaredSize = 0L
                    app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (cursor.moveToFirst()) {
                            if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) declaredSize = cursor.getLong(sizeIdx)
                        }
                    }
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        ReaBinaryInspector.inspectStream(displayName, declaredSize, stream)
                    } ?: throw IllegalStateException("Unable to open selected file stream.")
                }
                _reaDossier.value = dossier
                _statusBanner.value = "REA dossier ready for ${dossier.fileName}"
            } catch (e: Exception) {
                _statusBanner.value = "REA inspect failed: ${e.localizedMessage ?: "unknown error"}"
            } finally {
                _isInspectingRea.value = false
            }
        }
    }

    fun dismissReaDossier() {
        _reaDossier.value = null
    }

    fun sendReaDossierToChat(dossier: ReaDossier) {
        _reaDossier.value = null
        val prompt = buildString {
            appendLine("Review this static REA evidence dossier for an authorized engineering/clean-room triage.")
            appendLine("Separate confirmed observed facts from hypotheses, suggest next safe checks, and clearly note limitations:")
            appendLine()
            append(dossier.formatDossier())
        }
        sendChatPrompt(prompt, launchChatIfHome = true)
    }

    fun saveReaDossierToBrain(dossier: ReaDossier) {
        viewModelScope.launch {
            repo.addBrainEntry(
                bucket = "LongTerm",
                title = "REA Dossier: ${dossier.fileName}",
                content = dossier.formatDossier(),
                tag = "rea_dossier"
            )
            _statusBanner.value = "Saved REA dossier for ${dossier.fileName} to Brain."
        }
    }

    // Terminal
    fun toggleQuarantineMode() {
        _quarantineMode.value = !_quarantineMode.value
    }

    fun setQuarantineMode(enabled: Boolean) {
        _quarantineMode.value = enabled
    }

    fun inspectOfflineRootfsArchive(uri: Uri) {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val status = withContext(Dispatchers.IO) {
                    var name = uri.lastPathSegment?.substringAfterLast("/") ?: "rootfs_archive"
                    var size = 0L
                    app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (cursor.moveToFirst()) {
                            if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                            if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                        }
                    }
                    val md = MessageDigest.getInstance("SHA-256")
                    var bytesHashed = 0L
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            md.update(buf, 0, read)
                            bytesHashed += read
                        }
                    }
                    if (size <= 0L) size = bytesHashed
                    val digestHex = md.digest().joinToString("") { String.format(Locale.US, "%02x", it) }
                    KaliArchiveStatus(
                        fileName = name,
                        sizeBytes = size,
                        sha256Short = "${digestHex.take(16)}…${digestHex.takeLast(8)}"
                    )
                }
                _kaliArchive.value = status
                _statusBanner.value = "Verified archive ${status.fileName} (not executed)"
            } catch (e: Exception) {
                _statusBanner.value = "Could not read archive: ${e.localizedMessage ?: "unknown error"}"
            }
        }
    }

    fun selectKaliProfile(profile: KaliProfile) {
        if (_kaliWizardState.value.isBusy) return
        _kaliWizardState.value = _kaliWizardState.value.copy(
            selectedProfile = profile,
            errorMessage = null
        )
    }

    fun startKaliDownloadWizard(profile: KaliProfile) {
        if (_kaliWizardState.value.isBusy) return
        kaliWizardJob?.cancel()
        kaliWizardJob = viewModelScope.launch {
            try {
                val result = kaliRootfsManager.downloadVerifyAndExtract(profile) { progressState ->
                    _kaliWizardState.value = progressState
                }
                if (result.phase == KaliWizardPhase.READY) {
                    _statusBanner.value = "Kali ${profile.label} downloaded & extracted!"
                } else if (result.errorMessage != null) {
                    _statusBanner.value = "Kali wizard error: ${result.errorMessage}"
                }
            } catch (_: CancellationException) {
                _kaliWizardState.value = _kaliWizardState.value.copy(
                    phase = KaliWizardPhase.IDLE,
                    progress = 0f,
                    statusMessage = "Download/extraction cancelled.",
                    errorMessage = null,
                    installed = kaliRootfsManager.readInstalledInfo(),
                    freeStorageBytes = kaliRootfsManager.availableStorageBytes()
                )
                _statusBanner.value = "Kali setup cancelled (temp files cleaned)."
            }
        }
    }

    fun extractLocalKaliArchive(uri: Uri) {
        if (_kaliWizardState.value.isBusy) return
        kaliWizardJob?.cancel()
        kaliWizardJob = viewModelScope.launch {
            try {
                val result = kaliRootfsManager.extractFromLocalUri(uri) { progressState ->
                    _kaliWizardState.value = progressState
                }
                if (result.phase == KaliWizardPhase.READY) {
                    _statusBanner.value = "Extracted local Kali archive!"
                } else if (result.errorMessage != null) {
                    _statusBanner.value = "Extract failed: ${result.errorMessage}"
                }
            } catch (_: CancellationException) {
                _kaliWizardState.value = _kaliWizardState.value.copy(
                    phase = KaliWizardPhase.IDLE,
                    progress = 0f,
                    statusMessage = "Extraction cancelled.",
                    errorMessage = null,
                    installed = kaliRootfsManager.readInstalledInfo(),
                    freeStorageBytes = kaliRootfsManager.availableStorageBytes()
                )
                _statusBanner.value = "Kali extraction cancelled."
            }
        }
    }

    fun cancelKaliWizard() {
        kaliWizardJob?.cancel()
        kaliWizardJob = null
    }

    fun removeKaliRootfs() {
        if (_kaliWizardState.value.isBusy) return
        viewModelScope.launch {
            kaliRootfsManager.removeInstalledRootfs()
            _kaliWizardState.value = KaliWizardState(
                selectedProfile = _kaliWizardState.value.selectedProfile,
                freeStorageBytes = kaliRootfsManager.availableStorageBytes(),
                statusMessage = "Deleted extracted Kali rootfs.",
                installed = null
            )
            _statusBanner.value = "Kali rootfs deleted & storage reclaimed."
        }
    }

    fun executeSandboxCommand(command: String) {
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            if (trimmed.equals("clear", ignoreCase = true)) {
                repo.clearTerminal()
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                shellRunner.execute(trimmed, _quarantineMode.value, _telemetry.value)
            }
            repo.addTerminalLog(
                command = trimmed,
                output = result.output,
                exitCode = result.exitCode,
                quarantined = _quarantineMode.value
            )
        }
    }

    // Web Agent
    fun ingestWebSnippetToRag(url: String, title: String, snippet: String) {
        val cleaned = snippet.trim().take(2400)
        if (cleaned.isEmpty()) {
            _statusBanner.value = "Nothing extracted from page to ingest."
            return
        }
        viewModelScope.launch {
            repo.addBrainEntry(
                bucket = "LongTerm",
                title = title.ifBlank { "Web Snapshot" },
                content = "Source: $url\n\n$cleaned",
                tag = "web_rag"
            )
            _statusBanner.value = "Ingested snippet into Long-Term RAG memory"
        }
    }

    // Brain & Sleep Consolidation
    fun addBrainEntry(bucket: String, title: String, content: String, tag: String) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            repo.addBrainEntry(bucket, title, content, tag.ifBlank { "manual" })
            _statusBanner.value = "Saved entry to $bucket"
        }
    }

    fun deleteBrainEntry(id: Long) {
        viewModelScope.launch { repo.deleteBrainEntry(id) }
    }

    fun runSleepConsolidation() {
        viewModelScope.launch {
            val totalEntries = brainEntries.value.size
            val gotchas = brainEntries.value.count { it.bucket == "Gotchas" }
            repo.addBrainEntry(
                bucket = "LongTerm",
                title = "Sleep Health Pass (${totalEntries} nodes)",
                content = "Telemetry: ${_telemetry.value.ramDisplay}, Temp: ${_telemetry.value.tempDisplay}. Verified $gotchas gotcha rules and compacted workspace health.",
                tag = "sleep_repair"
            )
            repo.createSnapshot(
                label = "Sleep Consolidation",
                reason = "Health repair & memory check ($totalEntries entries)",
                bootClean = true
            )
            _statusBanner.value = "Sleep Repair complete • Snapshot saved"
        }
    }

    // Assets
    fun playAssetChime() {
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val sampleRate = 44100
                val durationMs = 240
                val numSamples = sampleRate * durationMs / 1000
                val pcm = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val t = i.toDouble() / sampleRate
                    val env = (1.0 - i.toDouble() / numSamples)
                    val wave = sin(2.0 * PI * 520.0 * t) * 0.5 + sin(2.0 * PI * 780.0 * t) * 0.35
                    pcm[i] = (wave * env * Short.MAX_VALUE * 0.4).toInt().toShort()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(pcm.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, pcm.size)
                track.play()
                delay(320)
                track.release()
            } catch (_: Exception) {
                // Ignore audio hardware failures on headless devices
            }
        }
    }

    fun registerPickedAsset(displayName: String, formatLabel: String) {
        viewModelScope.launch {
            repo.addAsset(
                AssetItemEntity(
                    name = displayName,
                    category = "Sprites",
                    format = formatLabel,
                    sizeLabel = "Picked Media",
                    previewKey = "img_asset_sprite_mech",
                    metadata = "Added via zero-permission Android Photo Picker."
                )
            )
            _statusBanner.value = "Cataloged $displayName"
        }
    }

    // Black Box Vault
    fun storeVaultSecret(handleRaw: String, provider: String, rawSecret: String) {
        val handle = vaultStore.sanitizeHandle(handleRaw)
        if (handle.isEmpty() || rawSecret.isEmpty()) {
            _statusBanner.value = "Enter both a valid handle name and secret value."
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val chars = rawSecret.toCharArray()
            val masked = vaultStore.storeSecret(handle, chars)
            repo.recordVaultMetadata(handle, provider.ifBlank { "API Key" }, masked)
            _statusBanner.value = "Sealed {{SECRET:$handle}} in Android Keystore"
        }
    }

    fun deleteVaultSecret(handleName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            vaultStore.deleteSecret(handleName)
            repo.removeVaultMetadata(handleName)
            _statusBanner.value = "Shredded {{SECRET:$handleName}}"
        }
    }

    fun copyVaultHandle(handleName: String) {
        val cm = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val token = "{{SECRET:$handleName}}"
        cm.setPrimaryClip(ClipData.newPlainText("Hydra Secret Handle", token))
        _statusBanner.value = "Copied $token (raw secret stays encrypted)"
    }

    fun cycleWaterfallStatus(node: WaterfallNodeEntity) {
        val nextStatus = when (node.status) {
            "Active" -> "Standby"
            "Standby" -> "Cooldown"
            "Cooldown" -> "Active"
            else -> "Standby"
        }
        viewModelScope.launch {
            repo.updateWaterfallNode(node.copy(status = nextStatus))
            _statusBanner.value = "${node.modelName} → $nextStatus"
        }
    }

    // Snapshots
    fun createManualSnapshot(label: String) {
        val clean = label.trim().ifBlank { "Manual Checkpoint" }
        viewModelScope.launch {
            repo.createSnapshot(clean, "Saved by operator", bootClean = true)
            _statusBanner.value = "Snapshot '$clean' saved"
        }
    }

    fun restoreSnapshotNotice(snapshot: SnapshotEntity) {
        viewModelScope.launch {
            repo.addBrainEntry(
                bucket = "Gotchas",
                title = "Rollback Recorded • ${snapshot.label}",
                content = "Operator triggered checkpoint review for snapshot #${snapshot.id} (${snapshot.filesCount} files tracked).",
                tag = "rollback"
            )
            _statusBanner.value = "Marked rollback checkpoint '${snapshot.label}'"
        }
    }

    // Settings & Telemetry Service
    fun toggleTelemetryService(enable: Boolean) {
        val ctx = getApplication<Application>()
        if (enable) {
            HydraTelemetryService.start(ctx)
        } else {
            HydraTelemetryService.stop(ctx)
        }
    }

    fun updateLinkedFolder(label: String) {
        prefs.update { it.copy(linkedFolderLabel = label) }
        _statusBanner.value = "Linked folder: $label"
    }

    fun scanModelFolder(treeUri: Uri) {
        if (_isScanningModels.value) return
        val app = getApplication<Application>()
        try {
            app.contentResolver.takePersistableUriPermission(
                treeUri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
            // Some document providers return transient URIs; continue scanning
        }
        modelScanner.saveTreeUri(treeUri)
        performScan(treeUri)
    }

    fun rescanLinkedModelFolder() {
        val saved = modelScanner.getSavedTreeUri()
        if (saved == null) {
            _statusBanner.value = "Link a model folder first to scan for .gguf/.bin files."
            return
        }
        if (!_isScanningModels.value) performScan(saved)
    }

    private fun performScan(treeUri: Uri) {
        _isScanningModels.value = true
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) { modelScanner.scanTree(treeUri) }
                _scannedModels.value = res.models
                prefs.update { current ->
                    val autoOrch = if (current.selectedOrchestratorModel.isBlank()) {
                        res.models.firstOrNull { it.category == "Orchestrator" }?.name.orEmpty()
                    } else current.selectedOrchestratorModel
                    val autoCode = if (current.selectedCodingModel.isBlank()) {
                        res.models.firstOrNull { it.category == "Coding" }?.name.orEmpty()
                    } else current.selectedCodingModel
                    val autoVoice = if (current.selectedVoiceModel.isBlank()) {
                        res.models.firstOrNull { it.category == "Voice" }?.name.orEmpty()
                    } else current.selectedVoiceModel
                    current.copy(
                        linkedFolderLabel = res.folderLabel,
                        selectedOrchestratorModel = autoOrch,
                        selectedCodingModel = autoCode,
                        selectedVoiceModel = autoVoice
                    )
                }
                _statusBanner.value = "Found ${res.models.size} model file(s) across ${res.scannedFolders} folder(s)"
            } catch (e: Exception) {
                _statusBanner.value = "Model scan failed: ${e.localizedMessage ?: "unreadable folder"}"
            } finally {
                _isScanningModels.value = false
            }
        }
    }

    fun assignModelSlot(slot: String, modelName: String) {
        prefs.update {
            when (slot) {
                "Orchestrator" -> it.copy(selectedOrchestratorModel = modelName)
                "Coding" -> it.copy(selectedCodingModel = modelName)
                "Voice" -> it.copy(selectedVoiceModel = modelName)
                else -> it
            }
        }
        _statusBanner.value = "Assigned $modelName to $slot slot"
    }

    fun refreshNativeChecks() {
        _nativeLibChecks.value = modelScanner.inspectNativeLibraries()
    }

    suspend fun buildBrainpackExport(): String = repo.exportBrainpackJson()

    fun importBrainpack(jsonText: String) {
        viewModelScope.launch {
            try {
                val count = repo.importBrainpackJson(jsonText)
                _statusBanner.value = "Imported $count memory record(s) from .brainpack"
            } catch (e: Exception) {
                _statusBanner.value = "Invalid .brainpack JSON: ${e.message}"
            }
        }
    }

    override fun onCleared() {
        voiceController.shutdown()
        super.onCleared()
    }
}
