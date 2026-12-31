package com.nxc.zooz.core.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// ── Dark Slate Glass Standard Palette ───────────────────────────────────────
val ZoozBackground               = Color(0xFF0B0F17)   // Viewport/Main background #0B0F17
val ZoozSurface                  = Color(0xFF141A24)   // Dark Slate Glass Surface #141A24
val ZoozSurfaceElevated          = Color(0xFF18202C)   // Slightly elevated card/bar
val ZoozSurfaceHighlight         = Color(0xFF1C2636)   // Selected/highlighted item

// ── Uniform Thin Glass Border ─────────────────────────────────────────────
val ZoozBorderColor              = Color.White.copy(alpha = 0.10f)
val ZoozBorderColorSubtle        = Color.White.copy(alpha = 0.08f)
val ZoozGlassBorder              = BorderStroke(1.dp, ZoozBorderColor)

// ── Functional Accents ───────────────────────────────────────────────────────
val ZoozAccentCyan               = Color(0xFF22D3EE)   // Cyan-400
val ZoozAccentTeal               = Color(0xFF2DD4BF)   // Teal-400
val ZoozAccentEmerald            = Color(0xFF10B981)   // Emerald-500
val ZoozAccentIndigo             = Color(0xFF818CF8)   // Indigo-400
val ZoozAccentRose               = Color(0xFFF43F5E)   // Rose-500 (Destructive/Stop)

// ── Primary / Secondary / Tertiary Theme Color Definitions ──────────────────
val ZoozPrimaryDark              = ZoozAccentTeal
val ZoozOnPrimaryDark            = Color(0xFF002926)
val ZoozPrimaryContainerDark     = Color(0xFF004D45)
val ZoozOnPrimaryContainerDark   = Color(0xFF99F6E4)

val ZoozSecondaryDark            = ZoozAccentIndigo
val ZoozOnSecondaryDark          = Color(0xFF1E1B4B)
val ZoozSecondaryContainerDark   = Color(0xFF312E81)
val ZoozOnSecondaryContainerDark = Color(0xFFE0E7FF)

val ZoozTertiaryDark             = ZoozAccentCyan
val ZoozOnTertiaryDark           = Color(0xFF00363A)
val ZoozTertiaryContainerDark    = Color(0xFF004F54)
val ZoozOnTertiaryContainerDark  = Color(0xFFCBF5FF)

val ZoozBackgroundDark           = ZoozBackground
val ZoozSurfaceDark              = ZoozSurface
val ZoozSurfaceVariantDark       = ZoozSurface
val ZoozSurfaceContainerDark     = ZoozSurface
val ZoozOnSurfaceDark            = Color(0xFFE2E8F0)
val ZoozOnSurfaceVariantDark     = Color(0xFF94A3B8)
val ZoozOutlineDark              = ZoozBorderColor
val ZoozOutlineVariantDark       = ZoozBorderColorSubtle

// ── Semantic ─────────────────────────────────────────────────────────────────
val ZoozSuccessColor             = ZoozAccentEmerald
val ZoozWarningColor             = Color(0xFFFBBF24)   // Amber-400
val ZoozErrorColor               = ZoozAccentRose
val ZoozErrorContainerDark       = Color(0xFF3B1515)
val ZoozOnErrorContainerDark     = Color(0xFFFFDAD6)

// ── Terminal ─────────────────────────────────────────────────────────────────
val TerminalCanvasBg             = Color(0xFF050709)   // Deepest black
val TerminalTextDefault          = Color(0xFFCDD5E0)   // Slate-200
val TerminalCursorColor          = ZoozAccentTeal
val TerminalSelectionBg          = Color(0x402DD4BF)

// ── Top Bar Gradient Stops ───────────────────────────────────────────────────
val TopBarStartColor             = Color(0xFF0D1520)
val TopBarEndColor               = Color(0xFF0A1118)

