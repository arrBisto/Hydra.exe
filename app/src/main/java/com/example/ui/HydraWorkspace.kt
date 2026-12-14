package com.example.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCobalt
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.AccentMagenta
import com.example.ui.theme.AccentSilver
import com.example.ui.theme.AccentTeal
import com.example.ui.theme.AccentViolet

enum class HydraWorkspace(
    val routeId: String,
    val title: String,
    val subtitle: String,
    val accent: Color,
    val icon: ImageVector,
    val testTag: String
) {
    CHAT("chat_voice", "Chat & Voice", "Orchestrator • Diffs • Open-Talk", AccentCyan, Icons.Rounded.ChatBubble, "tile_chat"),
    AVATAR("avatar_stage", "Avatar Stage", "3D GLB/VRM • Talk • Lip-Sync", AccentMagenta, Icons.Rounded.ViewInAr, "tile_avatar"),
    PROJECTS("projects", "Projects", "Isolated Editor • AST • Scan", AccentIndigo, Icons.Rounded.Folder, "tile_projects"),
    BOTS("custom_bots", "Custom Bots", "Specialists • Voices • Budgets", AccentViolet, Icons.Rounded.AutoAwesome, "tile_bots"),
    TERMINAL("terminal", "Kali / Shell", "Sandbox • Quarantine • Rootfs", AccentEmerald, Icons.Rounded.Terminal, "tile_terminal"),
    WEB_AGENT("web_agent", "Web Agent", "HTTPS Browser • Mark • RAG", AccentAmber, Icons.Rounded.Language, "tile_web"),
    SKILLS("skills_plugins", "Skills & Plugins", "LuaJIT Tier-1 • Sandbox Scripts", AccentCobalt, Icons.Rounded.Extension, "tile_skills"),
    ASSETS("asset_library", "Asset Library", "Sprites • Meshes • Audio • Code", AccentCoral, Icons.Rounded.SportsEsports, "tile_assets"),
    BRAIN("brain_memory", "Brain & Memory", "Hippocampus • Scratchpad • Repair", AccentMagenta, Icons.Rounded.Psychology, "tile_brain"),
    DYNAMIC_TABS("dynamic_tabs", "Dynamic Tabs", "JSON UI Panels • Live Hooks", AccentCyan, Icons.Rounded.DashboardCustomize, "tile_dynamic_tabs"),
    SNAPSHOTS("snapshots", "Snapshots", "Restore Points • Crash Watchdog", AccentTeal, Icons.Rounded.Shield, "tile_snapshots"),
    SETTINGS("settings", "Settings", "Vault • Tokens • Hardware Guard", AccentSilver, Icons.Rounded.Settings, "tile_settings")
}
