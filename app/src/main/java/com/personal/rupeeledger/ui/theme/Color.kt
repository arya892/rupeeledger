package com.personal.rupeeledger.ui.theme

import androidx.compose.ui.graphics.Color

// User-locked Warm Minimal + Sage Green palette
val WarmCream = Color(0xFFF5F0E7)            // Dominant background
val WarmIvory = Color(0xFFFCFBF7)            // Primary card surface
val SageGreen = Color(0xFFE4E9D9)            // Primary sage green surface
val PaleSageWash = Color(0xFFECF0E4)         // Subtle pale green tint
val SoftBeige = Color(0xFFEDE6D8)            // Secondary soft beige card
val WarmLinenCard = Color(0xFFF1ECE2)        // Subtle linen inset
val MutedOlive = Color(0xFF68735C)           // Primary accent & actions
val MutedOliveDeep = Color(0xFF525C48)       // Pressed / strong olive contrast
val EarthyCharcoal = Color(0xFF292B22)       // Primary text
val WarmStone = Color(0xFF666457)            // Secondary muted text
val LinenBorder = Color(0xFFE3DCCD)          // Soft border hairline

// Dark mode — warm earthy olive-charcoal (zero dark navy)
val DarkCreamBg = Color(0xFF1B1C17)
val DarkCard = Color(0xFF23251F)
val DarkBeigeCard = Color(0xFF2B2A22)
val DarkSageCard = Color(0xFF262C22)
val DarkLinenInset = Color(0xFF2C2D25)
val DarkOliveAccent = Color(0xFFB3BE9F)
val DarkCharcoalText = Color(0xFFECE8DF)
val DarkMutedText = Color(0xFFA8A596)
val DarkBorder = Color(0xFF35362C)

// Mapped semantic Material tokens (zero blue / indigo / neon anywhere!)
val EmeraldPrimary = MutedOlive
val EmeraldOnPrimary = WarmIvory
val EmeraldContainerLight = SageGreen
val EmeraldOnContainerLight = EarthyCharcoal

val EmeraldPrimaryDark = DarkOliveAccent
val EmeraldOnPrimaryDark = Color(0xFF20241A)
val EmeraldContainerDark = DarkSageCard
val EmeraldOnContainerDark = DarkCharcoalText

val BlueAccent = MutedOlive
val BlueContainerLight = SoftBeige
val BlueOnContainerLight = EarthyCharcoal

val BlueAccentDark = DarkOliveAccent
val BlueContainerDark = DarkBeigeCard
val BlueOnContainerDark = DarkCharcoalText

val IncomeGreen = Color(0xFF4C6B4E)          // Botanical olive-sage income
val IncomeGreenDark = Color(0xFF9AB89A)
val ExpenseRed = Color(0xFFA35647)           // Muted terracotta clay
val ExpenseRedDark = Color(0xFFD68D7D)
val ExpenseContainerLight = Color(0xFFF4E8E3)
val ExpenseContainerDark = Color(0xFF3D2722)
val AmberWarning = Color(0xFF966C33)         // Warm ochre
val AmberWarningDark = Color(0xFFD5B178)
val AmberContainerLight = Color(0xFFF3E9D4)
val AmberContainerDark = Color(0xFF393020)
val NeutralTransfer = Color(0xFF7A7668)      // Warm taupe
val NeutralTransferDark = Color(0xFFABA798)

// Savings cards (clearly distinct, cohesive warm minimal)
val MothersSavingsTint = Color(0xFF5D5748)   // Warm olive-umber
val MothersSavingsTintDark = Color(0xFFD3CCB9)
val MothersSavingsBgLight = SoftBeige
val MothersSavingsBgDark = DarkBeigeCard

val MySavingsBgLight = SageGreen
val MySavingsBgDark = DarkSageCard

// Shared serene earthy chart palette (Analytics & Micro-Earnings)
val ChartPaletteLight = listOf(
    Color(0xFF68735C), // Muted olive
    Color(0xFF4C6B4E), // Botanical sage
    Color(0xFF9A8B6B), // Warm sand-khaki
    Color(0xFFA35647), // Muted terracotta
    Color(0xFF7E8A70), // Soft moss
    Color(0xFFB5A992)  // Pale oat-taupe
)
val ChartPaletteDark = listOf(
    Color(0xFFB3BE9F),
    Color(0xFF9AB89A),
    Color(0xFFC7B89A),
    Color(0xFFD68D7D),
    Color(0xFF9AA68D),
    Color(0xFFCFC6B2)
)

// Backwards-compatible aliases
val SurfaceLight = WarmCream
val CardLight = WarmIvory
val SurfaceVariantLight = WarmLinenCard
val OnSurfaceLight = EarthyCharcoal
val OnSurfaceMutedLight = WarmStone
val OutlineLight = LinenBorder

val SurfaceDark = DarkCreamBg
val CardDark = DarkCard
val SurfaceVariantDark = DarkLinenInset
val OnSurfaceDark = DarkCharcoalText
val OnSurfaceMutedDark = DarkMutedText
val OutlineDark = DarkBorder
