package os.meka.android.review

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaColors
import os.meka.core.domain.BalanceTone
import os.meka.core.domain.ReviewPageGold

/**
 * Review's inks (week 8, A15, core [ReviewPageGold]): the finish button is the page's one gold thing, so a met target or
 * habit and a goal's progress are in the strong ink, what's short is grey, and work over its hours, what kept slipping
 * and a save that failed are the calendar's amber (`ReviewInkTest` measures them on the bars' track and apart).
 */
internal object ReviewInk {
    fun met(c: MekaColors): Color = if (ReviewPageGold.MET_IS_GOLD) c.accent else c.textPrimary
    fun warning(c: MekaColors): Color = if (ReviewPageGold.WARNING_IS_GOLD) c.accent else c.calendar3

    /** Balance's status and bar; [quiet] is the grey of a short one (the trend's little bars use the third grey). */
    fun balance(c: MekaColors, tone: BalanceTone, quiet: Color = c.textSecondary): Color = when (tone) {
        BalanceTone.MET -> met(c)
        BalanceTone.OVER -> warning(c)
        BalanceTone.QUIET -> quiet
    }
}

/** A line that says something went wrong, else the second grey. */
@Composable
internal fun saidInk(refused: Boolean): Color = if (refused) ReviewInk.warning(Meka.colors) else Meka.colors.textSecondary
