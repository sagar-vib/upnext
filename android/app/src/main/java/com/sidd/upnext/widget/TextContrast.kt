package com.sidd.upnext.widget

import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Calendar colors are chosen for bars, and the light ones are hard to read as text on a light
 * background (dark ones likewise on dark). This moves a color toward black or white, keeping its
 * hue, just far enough to read clearly. The same as the Mac app's TextContrast.
 */
object TextContrast {
    /** WCAG's minimum contrast for small text. */
    private const val MINIMUM = 4.5

    /** [color], as 0xRRGGBB (alpha ignored), darkened or lightened as little as possible to read on [background]. */
    fun readable(color: Int, background: Int): Int {
        val target = if(luminance(background) > 0.5) 0x000000 else 0xFFFFFF
        var result = color and 0xFFFFFF
        var amount = 0.0
        while(ratio(result, background) < MINIMUM && amount < 1) {
            amount = min(amount + 0.05, 1.0)
            result = mix(color, target, amount)
        }
        return result
    }

    /** From 1 (no contrast) to 21 (black on white). */
    fun ratio(a: Int, b: Int): Double {
        val x = luminance(a)
        val y = luminance(b)
        return (max(x, y) + 0.05) / (min(x, y) + 0.05)
    }

    fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val value = ((color shr shift) and 0xFF) / 255.0
            return if(value <= 0.04045) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun mix(a: Int, b: Int, amount: Double): Int {
        fun channel(shift: Int): Int {
            val from = (a shr shift) and 0xFF
            val to = (b shr shift) and 0xFF
            return (from + (to - from) * amount).roundToInt() shl shift
        }
        return channel(16) or channel(8) or channel(0)
    }
}
