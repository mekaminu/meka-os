package os.meka.android.designsystem

import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Walk-through 2026-12-20, A15 (g03 9): gold is the one thing to tap next, never a data colour. The spending ring's first
 * tone was the accent itself, so the Needs line, a Fuel or Shopping slice and the colour picker's first swatch were all
 * gold; the fifth was a sand close to it. Every money tone (the ring, the category chips, the picker, goals' bars) now
 * stands clearly apart from the accent in both themes, as design/generate.mjs also checks.
 */
class MoneyToneGoldTest {
    @Test
    fun noMoneyToneReadsAsTheAccentGold() {
        listOf("dark" to MekaDarkColors, "light" to MekaLightColors).forEach { (mode, c) ->
            (0..6).forEach { tone ->
                val t = c.moneyTone(tone)
                val d = sqrt(listOf(t.red - c.accent.red, t.green - c.accent.green, t.blue - c.accent.blue).sumOf { (it * 255.0).let { v -> v * v } })
                assertTrue(d >= 40.0, "$mode money tone $tone is $d from the accent gold")
            }
        }
    }
}
