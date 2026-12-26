package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The paper-collage palette.
 *
 * These names are the app's original slot names, kept so every screen that already referenced them
 * picks up the new look without a rewrite. The values are the mockups' own colours: kraft cardboard,
 * cream and warm paper, ink, rubber-stamp red, stamped green and ochre.
 */

// Grounds: cardboard and the paper laid on top of it.
val DarkBgBase = Color(0xFFC4A57B)        // kraft cardboard
val DarkBgElevated = Color(0xFFF2E7D3)    // cream paper
val DarkObsidianCard = Color(0xFFF5EBD8)  // paper card
val DarkKeySurface = Color(0xFFF2E7D3)    // keypad paper key
val DarkAuroraBlue = Color(0xFFC4A57B)
val DarkAuroraTeal = Color(0xFFC4A57B)
val DarkAuroraEmerald = Color(0xFFC4A57B)

// Same grounds in the light slot, so the theme mode no longer changes the collage.
val LightBgBase = Color(0xFFC4A57B)
val LightBgElevated = Color(0xFFF2E7D3)
val LightAuroraSky = Color(0xFFC4A57B)
val LightAuroraMint = Color(0xFFC4A57B)
val LightAuroraIce = Color(0xFFC4A57B)

// Rubber-stamp inks.
val AmanCyan = Color(0xFF2F5D8A)          // stamp blue for interactive ink
val AmanCyanDeep = Color(0xFF24486B)
val AmanSafeGreen = Color(0xFF3F6B45)     // stamped green
val AmanSafeGlow = Color(0xFF3F6B45)
val AmanSuspiciousAmber = Color(0xFFB8791F) // ochre
val AmanSuspiciousGlow = Color(0xFFB8791F)
val AmanDangerRed = Color(0xFFB23A2E)     // stamp red
val AmanDangerGlow = Color(0xFFB23A2E)

// Inks printed on paper.
val InkDarkPrimary = Color(0xFF241C14)
val InkDarkSecondary = Color(0xFF6B5A45)
val InkLightPrimary = Color(0xFF241C14)
val InkLightSecondary = Color(0xFF6B5A45)
