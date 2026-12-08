package com.sidd.upnext.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.glance.unit.ColorProvider
import com.sidd.upnext.agenda.Urgency
import com.sidd.upnext.data.Appearance
import androidx.glance.color.ColorProvider as dayNight

/** The Mac widget's colors, in Light, Dark or following the phone. */
internal class Palette(private val appearance: Appearance) {
    private val lightBackground = Color(0xFFF6F6F7)
    private val darkBackground = Color(0xFF1F1F21)

    val background = adaptive(lightBackground, darkBackground)
    val primary = adaptive(Color(0xFF1C1C1E), Color(0xFFF2F2F7))
    val secondary = adaptive(Color(0xFF6E6E73), Color(0xFF98989F))
    val tertiary = adaptive(Color(0xFFAEAEB2), Color(0xFF636366))
    val accent = adaptive(Color(0xFF007AFF), Color(0xFF0A84FF))
    val onAccent = ColorProvider(Color.White)

    // Apple's higher-contrast system colors, as on the Mac, so small text stays readable.
    private val tight = adaptive(Color(0xFFD70015), Color(0xFFFF6961))
    private val short = adaptive(Color(0xFFA16207), Color(0xFFF2C14E))
    private val roomy = adaptive(Color(0xFF1E7A35), Color(0xFF3DD068))

    fun urgency(urgency: Urgency): ColorProvider = when(urgency) {
        Urgency.Tight -> tight
        Urgency.Short -> short
        Urgency.Roomy -> roomy
    }

    /** A calendar color, as ARGB, for text: darkened in light mode and lightened in dark mode as far as it takes to read. */
    fun eventText(color: Int): ColorProvider = adaptive(readable(color, lightBackground), readable(color, darkBackground))

    /** A calendar color, as ARGB, optionally faded. */
    fun event(color: Int, alpha: Float = 1f): ColorProvider = ColorProvider(Color(color).copy(alpha = alpha))

    /** A calendar color faded over the background, as an opaque color that can cover what's behind it. */
    fun tinted(color: Int, alpha: Float): ColorProvider {
        val tint = Color(color).copy(alpha = alpha)
        return adaptive(tint.compositeOver(lightBackground), tint.compositeOver(darkBackground))
    }

    private fun readable(color: Int, background: Color): Color =
        Color(TextContrast.readable(color, background.toArgb()) or 0xFF000000.toInt())

    private fun adaptive(light: Color, dark: Color): ColorProvider = when(appearance) {
        Appearance.Light -> ColorProvider(light)
        Appearance.Dark -> ColorProvider(dark)
        Appearance.System -> dayNight(day = light, night = dark)
    }
}
