package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.configureAppCheck
import com.example.ui.HydraViewModel
import com.example.ui.HydraWorkspace
import com.example.ui.screens.AssetLibraryScreen
import com.example.ui.screens.BrainMemoryScreen
import com.example.ui.screens.ChatVoiceScreen
import com.example.ui.screens.CommandLauncherScreen
import com.example.ui.screens.CustomBotsScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SandboxTerminalScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SkillsPluginsScreen
import com.example.ui.screens.SnapshotsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SplashWizardScreen
import com.example.ui.screens.WebAgentScreen
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.HydraTheme
import com.example.ui.theme.OledBlack
import com.example.ui.theme.OledSurfaceElevated
import com.example.ui.theme.TextPrimary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(OledBlack.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(OledBlack.toArgb())
        )
        setContent {
            HydraTheme {
                HydraAppRoot()
            }
        }
    }
}

@Composable
private fun HydraAppRoot(vm: HydraViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val activeWorkspace by vm.activeWorkspace.collectAsStateWithLifecycle()
    val telemetry by vm.telemetry.collectAsStateWithLifecycle()
    val messages by vm.messages.collectAsStateWithLifecycle()
    val projects by vm.projects.collectAsStateWithLifecycle()
    val selectedProject by vm.selectedProject.collectAsStateWithLifecycle()
    val projectFiles by vm.projectFiles.collectAsStateWithLifecycle()
    val scanFindings by vm.scanFindings.collectAsStateWithLifecycle()
    val bots by vm.bots.collectAsStateWithLifecycle()
    val skills by vm.skills.collectAsStateWithLifecycle()
    val assets by vm.assets.collectAsStateWithLifecycle()
    val brainEntries by vm.brainEntries.collectAsStateWithLifecycle()
    val snapshots by vm.snapshots.collectAsStateWithLifecycle()
    val vaultEntries by vm.vaultEntries.collectAsStateWithLifecycle()
    val terminalLogs by vm.terminalLogs.collectAsStateWithLifecycle()
    val waterfallNodes by vm.waterfallNodes.collectAsStateWithLifecycle()
    val isGenerating by vm.isGenerating.collectAsStateWithLifecycle()
    val streamingReply by vm.streamingReply.collectAsStateWithLifecycle()
    val chatError by vm.chatError.collectAsStateWithLifecycle()
    val taskStage by vm.taskStage.collectAsStateWithLifecycle()
    val isSpeaking by vm.isSpeaking.collectAsStateWithLifecycle()
    val isListening by vm.isListening.collectAsStateWithLifecycle()
    val partialTranscript by vm.partialTranscript.collectAsStateWithLifecycle()
    val soundLevel by vm.soundLevel.collectAsStateWithLifecycle()
    val voiceError by vm.voiceError.collectAsStateWithLifecycle()
    val openTalkEnabled by vm.openTalkEnabled.collectAsStateWithLifecycle()
    val quarantineMode by vm.quarantineMode.collectAsStateWithLifecycle()
    val kaliArchive by vm.kaliArchive.collectAsStateWithLifecycle()
    val kaliWizardState by vm.kaliWizardState.collectAsStateWithLifecycle()
    val scannedModels by vm.scannedModels.collectAsStateWithLifecycle()
    val isScanningModels by vm.isScanningModels.collectAsStateWithLifecycle()
    val nativeLibChecks by vm.nativeLibChecks.collectAsStateWithLifecycle()
    val reaDossier by vm.reaDossier.collectAsStateWithLifecycle()
    val isInspectingRea by vm.isInspectingRea.collectAsStateWithLifecycle()
    val wizardStep by vm.wizardStep.collectAsStateWithLifecycle()
    val wizardLogs by vm.wizardLogs.collectAsStateWithLifecycle()
    val wizardRunning by vm.wizardRunning.collectAsStateWithLifecycle()
    val statusBanner by vm.statusBanner.collectAsStateWithLifecycle()

    var showSplash by rememberSaveable { mutableStateOf(true) }
    var showWizard by rememberSaveable { mutableStateOf(!settings.wizardCompleted) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusBanner) {
        val msg = statusBanner
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            vm.dismissBanner()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledBlack)
    ) {
        AnimatedContent(
            targetState = when {
                showSplash -> 0
                showWizard -> 1
                else -> 2
            },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "app_entry_transition"
        ) { stage ->
            if (stage == 0) {
                SplashScreen(
                    onStartClick = {
                        showWizard = !settings.wizardCompleted
                        showSplash = false
                    }
                )
            } else if (stage == 1) {
                SplashWizardScreen(
                    currentStep = wizardStep,
                    logs = wizardLogs,
                    isRunning = wizardRunning,
                    scannedModelCount = scannedModels.size,
                    bundledLibsCount = nativeLibChecks.count { it.bundled },
                    isScanningModels = isScanningModels,
                    onScanModelFolder = vm::scanModelFolder,
                    onRunBootstrap = { vm.runBootstrapWizard { showWizard = false } },
                    onSkipToLauncher = {
                        vm.prefs.update { it.copy(wizardCompleted = true) }
                        showWizard = false
                    }
                )
            } else {
                AnimatedContent(
                    targetState = activeWorkspace,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "workspace_transition"
                ) { workspace ->
                when (workspace) {
                    null -> CommandLauncherScreen(
                        telemetry = telemetry,
                        activeModelLabel = settings.selectedOrchestratorModel
                            .takeIf { it.isNotBlank() }
                            ?.substringBeforeLast(".")
                            ?.take(12)
                            ?.uppercase()
                            ?: "GEMINI LIVE",
                        activeBotsCount = bots.count { it.isEnabled },
                        swarmOnlineCount = waterfallNodes.count { it.tierType == "Cloud" && it.status == "Active" },
                        openTalkEnabled = openTalkEnabled,
                        onOpenWorkspace = vm::openWorkspace,
                        onQuickPromptSubmit = { prompt -> vm.sendChatPrompt(prompt, launchChatIfHome = true) },
                        onToggleOpenTalk = vm::toggleOpenTalk,
                        onSleepRepair = vm::runSleepConsolidation
                    )

                    HydraWorkspace.CHAT -> ChatVoiceScreen(
                        messages = messages,
                        isGenerating = isGenerating,
                        streamingReply = streamingReply,
                        chatError = chatError,
                        taskStage = taskStage,
                        isSpeaking = isSpeaking,
                        isListening = isListening,
                        partialTranscript = partialTranscript,
                        soundLevel = soundLevel,
                        voiceError = voiceError,
                        openTalkEnabled = openTalkEnabled,
                        voiceProfile = settings.activeVoiceProfile,
                        isLiveAiConnected = vm.isLiveAiConnected,
                        onHomeClick = vm::returnHome,
                        onSendPrompt = { vm.sendChatPrompt(it) },
                        onDismissError = vm::dismissChatError,
                        onDismissVoiceError = vm::dismissVoiceError,
                        onStartVoiceInput = { vm.startVoiceInput() },
                        onStopVoiceInput = vm::stopVoiceInput,
                        onToggleOpenTalk = vm::toggleOpenTalk,
                        onSpeakMessage = vm::speakMessage,
                        onStopSpeaking = vm::stopSpeaking,
                        onClearChat = vm::clearChatHistory,
                        onAttachMedia = { vm.sendChatPrompt(it) }
                    )

                    HydraWorkspace.PROJECTS -> ProjectsScreen(
                        projects = projects,
                        selectedProject = selectedProject,
                        projectFiles = projectFiles,
                        scanFindings = scanFindings,
                        onHomeClick = vm::returnHome,
                        onSelectProject = vm::selectProject,
                        onCreateProject = vm::createProject,
                        onAddFile = vm::addFileToProject,
                        onSaveFile = vm::saveProjectFile,
                        onScanSecrets = vm::runSecretScan,
                        onCreateSnapshot = vm::createProjectSnapshot
                    )

                    HydraWorkspace.BOTS -> CustomBotsScreen(
                        bots = bots,
                        onHomeClick = vm::returnHome,
                        onToggleBot = vm::toggleBot,
                        onCreateBot = vm::addCustomBot,
                        onDeleteBot = vm::deleteBot
                    )

                    HydraWorkspace.TERMINAL -> SandboxTerminalScreen(
                        logs = terminalLogs,
                        quarantineMode = quarantineMode,
                        kaliArchive = kaliArchive,
                        kaliWizardState = kaliWizardState,
                        nativeLibChecks = nativeLibChecks,
                        nativeLibDirPath = vm.nativeLibDirPath,
                        onHomeClick = vm::returnHome,
                        onSetQuarantineMode = vm::setQuarantineMode,
                        onExecuteCommand = vm::executeSandboxCommand,
                        onSelectKaliProfile = vm::selectKaliProfile,
                        onStartKaliDownload = vm::startKaliDownloadWizard,
                        onCancelKaliWizard = vm::cancelKaliWizard,
                        onRemoveKaliRootfs = vm::removeKaliRootfs,
                        onInspectArchive = vm::inspectOfflineRootfsArchive,
                        onExtractLocalArchive = vm::extractLocalKaliArchive,
                        onRefreshNativeChecks = vm::refreshNativeChecks
                    )

                    HydraWorkspace.WEB_AGENT -> WebAgentScreen(
                        onHomeClick = vm::returnHome,
                        onIngestToRag = vm::ingestWebSnippetToRag,
                        onStatusMessage = vm::showBanner
                    )

                    HydraWorkspace.SKILLS -> SkillsPluginsScreen(
                        skills = skills,
                        reaDossier = reaDossier,
                        isInspectingRea = isInspectingRea,
                        onHomeClick = vm::returnHome,
                        onToggleSkill = vm::toggleSkill,
                        onInspectFileWithRea = vm::inspectFileWithRea,
                        onDismissReaDossier = vm::dismissReaDossier,
                        onAnalyzeDossierInChat = vm::sendReaDossierToChat,
                        onSaveDossierToBrain = vm::saveReaDossierToBrain
                    )

                    HydraWorkspace.ASSETS -> AssetLibraryScreen(
                        assets = assets,
                        onHomeClick = vm::returnHome,
                        onPlayAudioPreview = vm::playAssetChime,
                        onAddPickedAsset = vm::registerPickedAsset
                    )

                    HydraWorkspace.BRAIN -> BrainMemoryScreen(
                        entries = brainEntries,
                        onHomeClick = vm::returnHome,
                        onAddEntry = vm::addBrainEntry,
                        onDeleteEntry = vm::deleteBrainEntry,
                        onRunSleepConsolidation = vm::runSleepConsolidation
                    )

                    HydraWorkspace.SNAPSHOTS -> SnapshotsScreen(
                        snapshots = snapshots,
                        onHomeClick = vm::returnHome,
                        onCreateSnapshot = vm::createManualSnapshot,
                        onRestoreSnapshot = vm::restoreSnapshotNotice
                    )

                    HydraWorkspace.SETTINGS -> SettingsScreen(
                        settings = settings,
                        scannedModels = scannedModels,
                        isScanningModels = isScanningModels,
                        vaultEntries = vaultEntries,
                        waterfallNodes = waterfallNodes,
                        onHomeClick = vm::returnHome,
                        onUpdateSettings = vm.prefs::update,
                        onToggleTelemetryService = vm::toggleTelemetryService,
                        onScanModelFolder = vm::scanModelFolder,
                        onRescanModels = vm::rescanLinkedModelFolder,
                        onAssignModelSlot = vm::assignModelSlot,
                        onAddVaultSecret = vm::storeVaultSecret,
                        onCopyVaultHandle = vm::copyVaultHandle,
                        onDeleteVaultSecret = vm::deleteVaultSecret,
                        onCycleWaterfallStatus = vm::cycleWaterfallStatus,
                        onReplayWizard = { showWizard = true },
                        onBuildBrainpack = vm::buildBrainpackExport,
                        onImportBrainpack = vm::importBrainpack,
                        onShowMessage = vm::showBanner
                    )
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 84.dp, start = 16.dp, end = 16.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                containerColor = OledSurfaceElevated,
                contentColor = TextPrimary,
                actionColor = AccentCyan
            )
        }
    }
}
