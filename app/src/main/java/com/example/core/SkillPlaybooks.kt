package com.example.core

import com.example.data.db.SkillEntity

data class PlaybookEntry(
    val name: String,
    val category: String,
    val runtime: String,
    val ramFootprint: String,
    val description: String,
    val sourceRepo: String,
    val promptGuidance: String,
    val defaultEnabled: Boolean
) {
    fun toSkillEntity(): SkillEntity = SkillEntity(
        name = name,
        category = category,
        runtime = runtime,
        description = description,
        ramFootprint = ramFootprint,
        isEnabled = defaultEnabled
    )
}

/**
 * Curated engineering playbooks distilled from:
 * - EL4CTEO/blender-skills (non-MCP headless Blender CLI scripts: blender --background --python)
 * - morluto/rea (evidence-based reverse engineering dossiers)
 * - storytold/craft-anything (Study -> Build -> Check & Refine clean-room loop)
 */
object SkillPlaybooks {
    const val CATEGORY_BLENDER = "Blender 3D"
    const val CATEGORY_REA = "REA"
    const val CATEGORY_CRAFT = "Craft Anything"

    val entries: List<PlaybookEntry> = listOf(
        // --- Non-MCP Blender CLI Skills (EL4CTEO/blender-skills) ---
        PlaybookEntry(
            name = "blender-core",
            category = CATEGORY_BLENDER,
            runtime = "Playbook • CLI",
            ramFootprint = "0 MB",
            description = "Headless Blender 4.x CLI automation via `blender --background --python` with no MCP server required.",
            sourceRepo = "EL4CTEO/blender-skills",
            promptGuidance = "blender-core: Emit self-contained headless bpy scripts runnable via `blender --background --factory-startup --python script.py -- <args>`. Clear scene cleanly, use explicit collection/object names, avoid bpy.ops when bmesh/data APIs work reliably headless, and print JSON status summaries.",
            defaultEnabled = true
        ),
        PlaybookEntry(
            name = "blender-hardsurface-modeling",
            category = CATEGORY_BLENDER,
            runtime = "Playbook • CLI",
            ramFootprint = "0 MB",
            description = "Procedural hard-surface bevels, booleans, creases, and modular sci-fi/mechanical geometry in bpy.",
            sourceRepo = "EL4CTEO/blender-skills",
            promptGuidance = "blender-hardsurface-modeling: Build clean quad-friendly meshes with parameterized dimensions, EXACT boolean solver guards, weighted normals/bevel modifiers with clamp overlap, and zero unapplied non-uniform scale before export.",
            defaultEnabled = false
        ),
        PlaybookEntry(
            name = "blender-retopology-uv",
            category = CATEGORY_BLENDER,
            runtime = "Playbook • CLI",
            ramFootprint = "0 MB",
            description = "Low-poly decimation/remesh budgets, seam placement, and packed non-overlapping UV islands for mobile/Godot.",
            sourceRepo = "EL4CTEO/blender-skills",
            promptGuidance = "blender-retopology-uv: Keep triangle budgets explicit (LOD0/LOD1/LOD2), verify UV island margins for mipmaps, eliminate flipped normals, and pack UVs into [0,1] without unintended overlap.",
            defaultEnabled = false
        ),
        PlaybookEntry(
            name = "blender-pbr-materials",
            category = CATEGORY_BLENDER,
            runtime = "Playbook • CLI",
            ramFootprint = "0 MB",
            description = "Principled BSDF material graphs wired for glTF 2.0 metallic-roughness export and ORM texture packing.",
            sourceRepo = "EL4CTEO/blender-skills",
            promptGuidance = "blender-pbr-materials: Author glTF-compatible Principled BSDF graphs (Base Color sRGB; Metallic/Roughness/Normal Non-Color). Avoid unsupported procedural nodes unless baking to image textures before export.",
            defaultEnabled = false
        ),
        PlaybookEntry(
            name = "blender-character-rigging",
            category = CATEGORY_BLENDER,
            runtime = "Playbook • CLI",
            ramFootprint = "0 MB",
            description = "Clean armature hierarchy, bone roll alignment, weight normalization, and game-ready IK/FK export prep.",
            sourceRepo = "EL4CTEO/blender-skills",
            promptGuidance = "blender-character-rigging: Keep deform bones under one clean root hierarchy, normalize vertex weights (max 4 influences per vertex for mobile/Godot), zero rest transforms, and separate control rig bones from exported deform bones.",
            defaultEnabled = false
        ),
        PlaybookEntry(
            name = "blender-lighting-lookdev",
            category = CATEGORY_BLENDER,
            runtime = "Playbook • CLI",
            ramFootprint = "0 MB",
            description = "Three-point studio rigs, HDRI look-dev previews, and OLED-friendly dark rim lighting in headless Cycles/EEVEE.",
            sourceRepo = "EL4CTEO/blender-skills",
            promptGuidance = "blender-lighting-lookdev: Set AgX color management, explicit camera focal length/framing, and deterministic sample counts for repeatable headless renders on CPU/ARM64.",
            defaultEnabled = false
        ),
        PlaybookEntry(
            name = "blender-asset-qa",
            category = CATEGORY_BLENDER,
            runtime = "Playbook • CLI",
            ramFootprint = "0 MB",
            description = "Automated pre-export QA checking triangle counts, scale, normals, missing textures, and bounding boxes.",
            sourceRepo = "EL4CTEO/blender-skills",
            promptGuidance = "blender-asset-qa: Include an automated bpy validation pass verifying applied scale (1,1,1), manifold/non-zero area faces, outward normals, vertex/tri count budget, UV presence, and missing texture paths; emit PASS/FAIL JSON.",
            defaultEnabled = false
        ),
        PlaybookEntry(
            name = "blender-export-pipelines",
            category = CATEGORY_BLENDER,
            runtime = "Playbook • CLI",
            ramFootprint = "0 MB",
            description = "Deterministic headless glTF/GLB, FBX, and USD export presets tailored for Godot 4 and mobile engines.",
            sourceRepo = "EL4CTEO/blender-skills",
            promptGuidance = "blender-export-pipelines: Export Godot 4-ready `.glb` via `bpy.ops.export_scene.gltf` with `export_yup=True`, `export_apply=True`, `export_materials='EXPORT'`, explicit selection filtering, and collision suffix conventions (`-col`, `-colonly`).",
            defaultEnabled = true
        ),
        PlaybookEntry(
            name = "blender-vrm-retarget",
            category = CATEGORY_BLENDER,
            runtime = "Playbook • CLI",
            ramFootprint = "0 MB",
            description = "Headless VRM/GLB/ZIP bone retargeting and humanoid auto-rigging workflow running inside Proot Kali.",
            sourceRepo = "Lilith-OS-Brain + blender-skills",
            promptGuidance = "blender-vrm-retarget: Map source/target humanoid bone chains explicitly (hips, spine, neck, limbs, digits), normalize rest pose T/A-pose offsets before baking constraints, keep <=4 bone influences per vertex, and emit GLB/VRM validation JSON headless.",
            defaultEnabled = false
        ),

        // --- REA: Reverse Engineer Anything (morluto/rea) ---
        PlaybookEntry(
            name = "rea-evidence-dossier",
            category = CATEGORY_REA,
            runtime = "On-Device + AI",
            ramFootprint = "1 MB",
            description = "Evidence-first reverse engineering reports separating observed facts, hashes, hypotheses, and stated unknowns.",
            sourceRepo = "morluto/rea",
            promptGuidance = "rea-evidence-dossier: Structure every analysis as an Evidence Dossier with (1) Observed Facts (exact hashes, headers, byte magic, strings), (2) Hypotheses (explicitly labeled and confidence-rated), (3) Recommended Next Checks, and (4) Stated Limitations/Unknowns. Never invent symbols or behaviors not supported by evidence.",
            defaultEnabled = true
        ),
        PlaybookEntry(
            name = "rea-apk-elf-triage",
            category = CATEGORY_REA,
            runtime = "On-Device + AI",
            ramFootprint = "2 MB",
            description = "Read-only static triage workflow for APKs, DEX, ELF `.so` libs, PE, and Mach-O headers for authorized analysis.",
            sourceRepo = "morluto/rea",
            promptGuidance = "rea-apk-elf-triage: Prioritize safe static inspection (ABI/endianness, dynamic libs, permissions, exported components, entropy anomalies for packed/compressed blobs, and string indicators). Note when full disassembly/decompilation requires external tools like readelf/jadx/Ghidra in Kali.",
            defaultEnabled = true
        ),
        PlaybookEntry(
            name = "rea-web-js-audit",
            category = CATEGORY_REA,
            runtime = "Playbook • AI",
            ramFootprint = "0 MB",
            description = "Traces bundled JS/Electron/WebView modules, API endpoints, source maps, and client-side state schemas.",
            sourceRepo = "morluto/rea",
            promptGuidance = "rea-web-js-audit: Map entry points, storage keys, network endpoints, IPC bridges, and state serialization formats from observed JS/HTML evidence. Flag hard-coded public identifiers vs actual secrets accurately and note obfuscation/minification limits.",
            defaultEnabled = false
        ),

        // --- Craft Anything (storytold/craft-anything) ---
        PlaybookEntry(
            name = "craft-study-build-check",
            category = CATEGORY_CRAFT,
            runtime = "Playbook • AI",
            ramFootprint = "0 MB",
            description = "Iterative Study -> Build -> Check & Refine engineering loop for recreating interfaces, tools, or engines cleanly.",
            sourceRepo = "storytold/craft-anything",
            promptGuidance = "craft-study-build-check: Follow the 3-phase loop strictly — (1) STUDY: inventory observable structure, inputs/outputs, invariants, and edge cases; (2) BUILD: propose a minimal working vertical slice first; (3) CHECK & REFINE: define concrete verification checks and refine discrepancies one step at a time.",
            defaultEnabled = true
        ),
        PlaybookEntry(
            name = "craft-cleanroom-rebuild",
            category = CATEGORY_CRAFT,
            runtime = "Playbook • AI",
            ramFootprint = "0 MB",
            description = "Clean-room specification drafting to re-implement file formats, shaders, or app workflows from behavioral specs.",
            sourceRepo = "storytold/craft-anything",
            promptGuidance = "craft-cleanroom-rebuild: Separate observable specification (data schema, UI states, timing, math/protocol invariants) from original source/assets so the rebuild uses fresh idiomatic Kotlin/Rust/GDScript/C++20 code and original assets only.",
            defaultEnabled = false
        )
    )

    private val entriesByName: Map<String, PlaybookEntry> = entries.associateBy { it.name }

    fun findByName(name: String): PlaybookEntry? = entriesByName[name]

    fun guidanceForEnabledSkills(enabledNames: Set<String>, maxCount: Int = 6): List<String> =
        entries
            .filter { it.name in enabledNames }
            .take(maxCount)
            .map { it.promptGuidance }
}
