package com.example.data.db

object HydraSeedData {
    suspend fun seedIfEmpty(dao: HydraDao) {
        if (dao.countProjects() == 0) {
            val coreId = dao.insertProject(
                ProjectEntity(
                    name = "hydra-stageguard-core",
                    language = "C++20 / Rust",
                    branch = "main",
                    description = "Single-slot memory lock, thermal throttling curve, and handle-redacted vault spec.",
                    lastCommitMsg = "feat: add meminfo watermark check before slot swap"
                )
            )
            dao.insertFile(
                ProjectFileEntity(
                    projectId = coreId,
                    path = "src/stage_guard.hpp",
                    astSymbols = "class StageGuard, acquireSlot(), releaseCurrent(), readThermalC()",
                    content = """
#pragma once
#include <atomic>
#include <cstdint>

namespace hydra {

struct ThermalState {
    float soc_celsius = 0.0f;
    uint32_t thread_budget = 4;
};

class StageGuard {
public:
    bool acquireSlot(const char* slot_name, uint64_t required_mb) {
        releaseCurrent();
        active_slot_ = slot_name;
        reserved_mb_.store(required_mb);
        return true;
    }

    void releaseCurrent() {
        reserved_mb_.store(0);
        active_slot_ = "IDLE";
    }

    ThermalState evaluateThermal(float celsius) const {
        if (celsius >= 43.0f) return {celsius, 2};
        return {celsius, 4};
    }

private:
    const char* active_slot_ = "IDLE";
    std::atomic<uint64_t> reserved_mb_{0};
};

} // namespace hydra
                    """.trimIndent()
                )
            )
            dao.insertFile(
                ProjectFileEntity(
                    projectId = coreId,
                    path = "src/vault_handles.rs",
                    astSymbols = "pub struct SecretHandle, resolve_handle(), redact_preview()",
                    content = """
pub struct SecretHandle {
    pub alias: String,
    pub masked: String,
}

impl SecretHandle {
    pub fn placeholder(&self) -> String {
        format!("{{{{SECRET:{}}}}}", self.alias)
    }

    pub fn redact_preview(raw_len: usize, tail: &str) -> String {
        if raw_len <= 4 {
            return "••••".to_string();
        }
        format!("••••{}", tail)
    }
}
                    """.trimIndent()
                )
            )
            dao.insertFile(
                ProjectFileEntity(
                    projectId = coreId,
                    path = "README.md",
                    astSymbols = "StageGuard Architecture, Memory Budgets, Thermal Thresholds",
                    content = """
# hydra-stageguard-core
Reference specification for single-slot RAM locking on 12GB ARM64 devices.

- Default Orchestrator slot: ~1.8GB
- Coding slot + draft model: ~5.0GB
- Thermal throttle threshold: 43.0 C
                    """.trimIndent()
                )
            )

            val godotId = dao.insertProject(
                ProjectEntity(
                    name = "godot-mech-arena",
                    language = "GDScript / GLSL",
                    branch = "feat/plasma-shader",
                    description = "Lightweight arena prototype reusing local sprites, energy core mesh, and plasma shaders.",
                    lastCommitMsg = "chore: tune rim shader emissive curve for OLED"
                )
            )
            dao.insertFile(
                ProjectFileEntity(
                    projectId = godotId,
                    path = "scripts/scout_drone.gd",
                    astSymbols = "extends CharacterBody3D, _physics_process(), apply_hover()",
                    content = """
extends CharacterBody3D

@export var hover_height: float = 1.6
@export var move_speed: float = 7.5
@export var turn_rate: float = 4.0

func _physics_process(delta: float) -> void:
    var input_dir = Input.get_vector("move_left", "move_right", "move_up", "move_down")
    var target_vel = Vector3(input_dir.x, 0.0, input_dir.y) * move_speed
    velocity = velocity.lerp(target_vel, delta * 8.0)
    move_and_slide()
                    """.trimIndent()
                )
            )
            dao.insertFile(
                ProjectFileEntity(
                    projectId = godotId,
                    path = "shaders/plasma_ribbon.gdshader",
                    astSymbols = "shader_type spatial, fragment()",
                    content = """
shader_type spatial;
render_mode unshaded, cull_disabled;

uniform vec3 tint_a : source_color = vec3(0.0, 0.898, 1.0);
uniform vec3 tint_b : source_color = vec3(0.925, 0.282, 0.600);
uniform float speed = 1.8;

void fragment() {
    float wave = sin(UV.x * 12.0 + TIME * speed) * 0.5 + 0.5;
    float scan = sin(UV.y * 80.0) * 0.08 + 0.92;
    ALBEDO = mix(tint_a, tint_b, wave) * scan;
}
                    """.trimIndent()
                )
            )
        }

        if (dao.countBots() == 0) {
            dao.insertBot(
                CustomBotEntity(
                    name = "Dolphin-3B Chief",
                    handle = "@chief",
                    role = "Chief Orchestrator & Review Gate",
                    assignedModel = "Offline Sample (3B Slot)",
                    voiceProfile = "af_bella (TTS)",
                    skillsSummary = "Scratchpad Sync • Gotcha Check • Routing",
                    ramBudgetMb = 1830,
                    isEnabled = true,
                    accentHex = 0xFF00E5FF
                )
            )
            dao.insertBot(
                CustomBotEntity(
                    name = "Coder-7B Architect",
                    handle = "@coder",
                    role = "Kotlin, Rust & C++20 Code Review",
                    assignedModel = "Offline Sample (7B Slot)",
                    voiceProfile = "af_sarah (TTS)",
                    skillsSummary = "AST Jump • Diff Patch • Secret Scan",
                    ramBudgetMb = 4460,
                    isEnabled = false,
                    accentHex = 0xFF6366F1
                )
            )
            dao.insertBot(
                CustomBotEntity(
                    name = "Shader & Godot Bot",
                    handle = "@godot",
                    role = "GLSL Shaders, GDScript & Asset Wiring",
                    assignedModel = "Offline Sample (3B Slot)",
                    voiceProfile = "am_adam (TTS)",
                    skillsSummary = "Shader Math • Scene Helper • RAG",
                    ramBudgetMb = 0,
                    isEnabled = false,
                    accentHex = 0xFFF43F5E
                )
            )
            dao.insertBot(
                CustomBotEntity(
                    name = "Binary Triage Bot",
                    handle = "@triage",
                    role = "Defensive Format & Header Inspection",
                    assignedModel = "Offline Sample (3B Slot)",
                    voiceProfile = "bf_emma (TTS)",
                    skillsSummary = "ELF/APK Metadata • YARA Templates",
                    ramBudgetMb = 0,
                    isEnabled = false,
                    accentHex = 0xFF10B981
                )
            )
        }

        if (dao.countSkills() == 0) {
            dao.insertSkills(
                listOf(
                    SkillEntity(
                        name = "AST Symbol Indexer",
                        category = "System & Web",
                        runtime = "LuaJIT Tier-1",
                        description = "Extracts functions, classes, and structs for instant jump-to-symbol inside Projects.",
                        ramFootprint = "0.5 MB",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Pre-Push Secret Guard",
                        category = "Crypto & Signing",
                        runtime = "LuaJIT Tier-1",
                        description = "Regex scanner checking diffs for API keys, tokens, and private key blocks.",
                        ramFootprint = "0.2 MB",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Keystore Handle Resolver",
                        category = "Crypto & Signing",
                        runtime = "LuaJIT Tier-1",
                        description = "Maps {{SECRET:*}} placeholders to Android Keystore-encrypted vault entries.",
                        ramFootprint = "0.4 MB",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "ELF / APK Header Reader",
                        category = "Analysis",
                        runtime = "Sandbox Script",
                        description = "Read-only metadata inspection of architectures, sections, and manifest entries.",
                        ramFootprint = "12 MB",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "YARA Rule Validator",
                        category = "Analysis",
                        runtime = "Sandbox Script",
                        description = "Validates defensive malware-triage YARA rule syntax against sample buffers.",
                        ramFootprint = "8 MB",
                        isEnabled = false
                    ),
                    SkillEntity(
                        name = "Godot 4 Scene Helper",
                        category = "Game Dev",
                        runtime = "LuaJIT Tier-1",
                        description = "Scaffolds GDScript controllers, signals, and OLED-tuned GLSL spatial shaders.",
                        ramFootprint = "0.6 MB",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "Asset Catalog Indexer",
                        category = "Game Dev",
                        runtime = "Sandbox Script",
                        description = "Tags sprites, meshes, audio clips, and shader presets for quick workspace recall.",
                        ramFootprint = "6 MB",
                        isEnabled = true
                    ),
                    SkillEntity(
                        name = "DOM Set-of-Mark Injector",
                        category = "System & Web",
                        runtime = "LuaJIT Tier-1",
                        description = "Numbers interactive controls inside the Web Agent for structured inspection and RAG capture.",
                        ramFootprint = "0.3 MB",
                        isEnabled = true
                    )
                )
            )
        }

        if (dao.countAssets() == 0) {
            dao.insertAssets(
                listOf(
                    AssetItemEntity(
                        name = "scout_drone_iso.png",
                        category = "Sprites",
                        format = "PNG • 1024×1024",
                        sizeLabel = "1.4 MB",
                        previewKey = "img_asset_sprite_mech",
                        metadata = "OLED matte charcoal chassis with coral/cyan emissive visor."
                    ),
                    AssetItemEntity(
                        name = "crystal_core_lod0.glb",
                        category = "3D_Models",
                        format = "GLB • 2,480 tris",
                        sizeLabel = "640 KB",
                        previewKey = "img_asset_mesh_core",
                        metadata = "Symmetric low-poly crystalline energy core with clean wireframe topology."
                    ),
                    AssetItemEntity(
                        name = "plasma_ribbon.gdshader",
                        category = "Shaders",
                        format = "GLSL • Spatial",
                        sizeLabel = "4 KB",
                        previewKey = "img_asset_shader_wave",
                        metadata = "Magenta/violet/cyan contour wave with subtle scanline modulation."
                    ),
                    AssetItemEntity(
                        name = "hydra_pulse_ui_chime.wav",
                        category = "SFX",
                        format = "WAV • 48kHz Mono",
                        sizeLabel = "182 KB",
                        previewKey = "audio",
                        metadata = "Synthesized on-device tone preview for boot and snapshot confirmations."
                    ),
                    AssetItemEntity(
                        name = "scout_drone.gd",
                        category = "Game_Logic",
                        format = "GDScript • 4.x",
                        sizeLabel = "2 KB",
                        previewKey = "code",
                        metadata = "Responsive CharacterBody3D hover movement controller."
                    ),
                    AssetItemEntity(
                        name = "neural_core_banner.jpg",
                        category = "Sprites",
                        format = "JPG • 16:9",
                        sizeLabel = "890 KB",
                        previewKey = "img_hydra_hero",
                        metadata = "OLED command header backdrop artwork."
                    )
                )
            )
        }

        if (dao.countBrainEntries() == 0) {
            dao.insertBrainEntry(
                BrainEntryEntity(
                    bucket = "Hippocampus",
                    title = "Hardware Profile Preference",
                    content = "Target OLED pure black (#000000) with 1dp #1E1E24 borders and JetBrains Mono for code, telemetry, and diffs.",
                    tag = "ui_profile"
                )
            )
            dao.insertBrainEntry(
                BrainEntryEntity(
                    bucket = "LongTerm",
                    title = "StageGuard Memory Discipline",
                    content = "Keep only one heavy inference slot allocated at a time. Check MemAvailable and battery/chassis temp before loading larger assets.",
                    tag = "memory_spec"
                )
            )
            dao.insertBrainEntry(
                BrainEntryEntity(
                    bucket = "Scratchpad",
                    title = "Active Milestone Board",
                    content = "1) Verify OLED Launcher telemetry bar\n2) Test Black Box Keystore handle storage\n3) Capture RAG doc snippet from Web Agent",
                    tag = "sprint_01"
                )
            )
            dao.insertBrainEntry(
                BrainEntryEntity(
                    bucket = "Gotchas",
                    title = "WebView Cleartext Blocked -> Require HTTPS",
                    content = "Trigger: Loading http:// URLs -> Error: ERR_CLEARTEXT_NOT_PERMITTED -> Solution: Enforce https:// scheme validation before WebView.loadUrl().",
                    tag = "security"
                )
            )
        }

        if (dao.countWaterfallNodes() == 0) {
            dao.insertWaterfallNodes(
                listOf(
                    WaterfallNodeEntity(
                        priorityOrder = 1,
                        modelName = "Firebase AI Logic (Gemini)",
                        provider = "Google AI Studio",
                        tierType = "Cloud",
                        status = "Needs Setup",
                        tokensUsed = 0
                    ),
                    WaterfallNodeEntity(
                        priorityOrder = 2,
                        modelName = "Dolphin-3B Chief (Sample)",
                        provider = "Local Orchestrator Slot",
                        tierType = "Offline",
                        status = "Active",
                        tokensUsed = 420
                    ),
                    WaterfallNodeEntity(
                        priorityOrder = 3,
                        modelName = "Qwen2.5-Coder-7B (Slot)",
                        provider = "Local Coding Slot",
                        tierType = "Offline",
                        status = "Standby",
                        tokensUsed = 0
                    ),
                    WaterfallNodeEntity(
                        priorityOrder = 4,
                        modelName = "OpenRouter Handle Route",
                        provider = "{{SECRET:OPENROUTER_KEY}}",
                        tierType = "Cloud",
                        status = "Standby",
                        tokensUsed = 0
                    )
                )
            )
        }
    }
}
