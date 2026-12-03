package com.sidd.upnext.widget

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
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

    /** A calendar color, as ARGB, optionally faded. */
    fun event(color: Int, alpha: Float = 1f): ColorProvider = ColorProvider(Color(color).copy(alpha = alpha))

    /** A calendar color faded over the background, as an opaque color that can cover what's behind it. */
    fun tinted(color: Int, alpha: Float): ColorProvider {
        val tint = Color(color).copy(alpha = alpha)
        return adaptive(tint.compositeOver(lightBackground), tint.compositeOver(darkBackground))
    }

    private fun adaptive(light: Color, dark: Color): ColorProvider = when(appearance) {
        Appearance.Light -> ColorProvider(light)
        Appearance.Dark -> ColorProvider(dark)
        Appearance.System -> dayNight(day = light, night = dark)
    }
}
