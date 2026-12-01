package com.example.carelink.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// "Warm Friendly" (Phase 4): big rounded white cards on a soft lilac ground,
// one indigo accent and a dark ink bar for navigation. Every text colour here
// passes WCAG AA (4.5:1) on the surface it is used on, in light and dark.

internal object Light {
    val Accent = Color(0xFF4F46E5)
    val AccentContainer = Color(0xFFE4E1FF)
    val OnAccentContainer = Color(0xFF3730A3)
    val Ground = Color(0xFFF6F4FF)
    val Surface = Color(0xFFFFFFFF)
    val Ink = Color(0xFF1E1B3A)
    val InkMuted = Color(0xFF55527A)
    val Line = Color(0xFFE6E3F5)
    val LineStrong = Color(0xFFCBC7E6)
    val Error = Color(0xFFB42318)
    val ErrorContainer = Color(0xFFFEE4E2)
}

internal object Dark {
    val Accent = Color(0xFFA9A4FF)
    val OnAccent = Color(0xFF1A1466)
    val AccentContainer = Color(0xFF34307A)
    val OnAccentContainer = Color(0xFFE4E1FF)
    val Ground = Color(0xFF100E1F)
    val Surface = Color(0xFF1B1930)
    val SurfaceHigh = Color(0xFF25223F)
    val Ink = Color(0xFFECEAF8)
    val InkMuted = Color(0xFFB3AFD0)
    val Line = Color(0xFF2F2B4A)
    val LineStrong = Color(0xFF4A4568)
    val Error = Color(0xFFFF8A80)
    val ErrorContainer = Color(0xFF4A1612)
}

/** A chip's fill and text colour. */
@Immutable
data class Tone(val container: Color, val content: Color)

/**
 * Colours Material's scheme has no slot for: one tone per request state, the
 * overdue warning, and the dark navigation bar. Read through [CareLinkTheme.colors].
 */
@Immutable
data class CareLinkColors(
    val neutral: Tone,
    val info: Tone,
    val warning: Tone,
    val danger: Tone,
    val success: Tone,
    val highPriority: Tone,
    /** Text for "Overdue by …". */
    val overdue: Color,
    /** Outline around cards: none on the light ground, a faint one in dark. */
    val cardBorder: Color,
    /** Unfilled segments of a progress bar. */
    val progressTrack: Color,
    /** The floating bottom bar and the coordinator's summary card. */
    val ink: Tone,
    /** The selected tab inside the bar. */
    val inkSelected: Tone,
)

internal val LightExtra = CareLinkColors(
    neutral = Tone(Color(0xFFEFEEF6), Color(0xFF3B3858)),
    info = Tone(Light.AccentContainer, Light.OnAccentContainer),
    warning = Tone(Color(0xFFFEF3C7), Color(0xFF92400E)),
    danger = Tone(Color(0xFFFEE2E2), Color(0xFF991B1B)),
    success = Tone(Color(0xFFDCFCE7), Color(0xFF166534)),
    highPriority = Tone(Color(0xFFFFEDD5), Color(0xFF9A3412)),
    overdue = Light.Error,
    cardBorder = Color.Transparent,
    progressTrack = Light.AccentContainer,
    ink = Tone(Color(0xFF1E1B3A), Color(0xFFD9D7EE)),
    inkSelected = Tone(Color.White, Color(0xFF1E1B3A)),
)

internal val DarkExtra = CareLinkColors(
    neutral = Tone(Color(0xFF2A2840), Color(0xFFD6D4E8)),
    info = Tone(Dark.AccentContainer, Dark.OnAccentContainer),
    warning = Tone(Color(0xFF45330A), Color(0xFFFDE3A0)),
    danger = Tone(Color(0xFF4C1515), Color(0xFFFECACA)),
    success = Tone(Color(0xFF123D24), Color(0xFFBBF7D0)),
    highPriority = Tone(Color(0xFF4A2410), Color(0xFFFED7AA)),
    overdue = Dark.Error,
    cardBorder = Dark.Line,
    progressTrack = Dark.Line,
    ink = Tone(Color(0xFF2C2950), Color(0xFFC9C6E4)),
    inkSelected = Tone(Dark.Accent, Dark.OnAccent),
)
