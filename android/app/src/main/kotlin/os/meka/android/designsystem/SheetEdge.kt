package os.meka.android.designsystem

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import os.meka.core.domain.SheetPlacement

/**
 * A bottom sheet's edge (walk-through week 9, A5: Work mode's Block sheet "past the frame" on the open Fold). On the
 * cover the sheet is the window's width and its rounded top rises from the screen's foot. On a window wider than the
 * sheet's 560 dp cap (the open Fold) it floats whole: lifted over the navigation bar by [SheetPlacement.FOOT_GAP_DP],
 * all four corners rounded, so it no longer reads as a card whose bottom runs off the screen. The lift takes the
 * navigation bar's inset, so the sheet's own `navigationBarsPadding()` inside it adds nothing more.
 */
@Composable
fun Modifier.sheetEdge(): Modifier {
    val gap = SheetPlacement.footGapDp(LocalConfiguration.current.screenWidthDp)
    return if (gap > 0) {
        this.navigationBarsPadding().padding(bottom = gap.dp).clip(RoundedCornerShape(MekaRadius.l))
    } else {
        this.clip(RoundedCornerShape(topStart = MekaRadius.l, topEnd = MekaRadius.l))
    }
}
