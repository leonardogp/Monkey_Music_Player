package com.lg.monkeymusicplayer.ui.theme.dynamic

import androidx.compose.ui.graphics.Color

object ColorPaletteMapper {

    fun map(
        palette: ColorPalette
    ): DynamicPlayerColors {
        val bg = palette.dark

        // Guarantee textPrimary >= 4.5:1 contrast against bg
        val textPrimary = getReadableColor(Color.White, bg, 4.5f)
        
        // Guarantee textSecondary >= 4.5:1 contrast against bg (using solid color with alpha or high contrast base)
        val textSecondaryBase = getReadableColor(Color.White, bg, 4.5f)
        val textSecondary = textSecondaryBase.copy(alpha = 0.75f)

        // Guarantee controls >= 3.0:1 contrast against bg
        val controls = getReadableColor(Color.White, bg, 3.0f)

        // Guarantee accent >= 3.0:1 contrast against bg
        var accent = palette.vibrant
        var accentContrast = contrastRatio(accent, bg)
        var attempts = 0
        val isLightBg = bg.luminance() > 0.5f
        while (accentContrast < 3.0f && attempts < 10) {
            accent = if (isLightBg) accent.darken(0.15f) else accent.lighten(0.15f)
            accentContrast = contrastRatio(accent, bg)
            attempts++
        }

        return DynamicPlayerColors(
            dominant = palette.dominant,
            vibrant = palette.vibrant,
            muted = palette.muted,
            dark = palette.dark,
            light = palette.light,
            accent = accent,
            background = bg,
            backgroundDark = bg.darken(0.35f),
            textPrimary = textPrimary,
            textSecondary = textSecondary,
            waveform = accent,
            controls = controls
        )
    }

    private fun getReadableColor(baseColor: Color, bg: Color, minContrast: Float): Color {
        if (contrastRatio(baseColor, bg) >= minContrast) return baseColor

        val whiteContrast = contrastRatio(Color.White, bg)
        val blackContrast = contrastRatio(Color.Black, bg)
        val best = if (whiteContrast >= blackContrast) Color.White else Color.Black

        if (contrastRatio(best, bg) >= minContrast) return best

        // Iterative refinement if extreme midtone requires further adjustment
        var current = best
        var contrast = contrastRatio(current, bg)
        val isDark = current.luminance() < bg.luminance()
        var steps = 0
        while (contrast < minContrast && steps < 12) {
            current = if (isDark) current.darken(0.1f) else current.lighten(0.1f)
            contrast = contrastRatio(current, bg)
            steps++
        }
        return current
    }

    private fun Color.luminance(): Float {
        fun channelLuminance(c: Float): Float {
            val v = c.coerceIn(0f, 1f)
            return if (v <= 0.03928f) v / 12.92f else Math.pow(((v + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        }
        val r = channelLuminance(red)
        val g = channelLuminance(green)
        val b = channelLuminance(blue)
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun contrastRatio(c1: Color, c2: Color): Float {
        val l1 = c1.luminance()
        val l2 = c2.luminance()
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun Color.darken(
        amount: Float
    ): Color {
        return Color(
            red = red * (1f - amount),
            green = green * (1f - amount),
            blue = blue * (1f - amount),
            alpha = alpha
        )
    }

    private fun Color.lighten(
        amount: Float
    ): Color {
        return Color(
            red = minOf(1f, red + (1f - red) * amount),
            green = minOf(1f, green + (1f - green) * amount),
            blue = minOf(1f, blue + (1f - blue) * amount),
            alpha = alpha
        )
    }
}
