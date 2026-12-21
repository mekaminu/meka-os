package os.meka.core.domain

/**
 * Where a bottom sheet sits (walk-through week 9, A5: Work mode's Block sheet "past the frame" on the open Fold).
 * On a narrow window (the cover) a sheet is the window's width, rises from its foot and its square bottom is the
 * screen's edge. On a window wider than the sheet's cap plus a gutter each side (the open Fold), the capped sheet
 * would float in the middle with its bottom running off the screen, so it **floats whole**: all four corners rounded
 * and a gap under it above the navigation bar (MekaSpace.xl, as Money's wide bill sheet has floated since the
 * 2026-11-15 walk-through).
 */
object SheetPlacement {
    /** The widest a bottom sheet is drawn (dp). */
    const val MAX_WIDTH_DP = 560
    /** The gutter kept each side of a floating sheet (dp). */
    const val GUTTER_DP = 16
    /** The gap kept under a floating sheet (dp). */
    const val FOOT_GAP_DP = 32

    /** True when a sheet capped at [maxWidthDp] in a window [windowWidthDp] wide floats whole. */
    fun floats(windowWidthDp: Int, maxWidthDp: Int = MAX_WIDTH_DP): Boolean = windowWidthDp >= maxWidthDp + 2 * GUTTER_DP

    /** The gap under the sheet: none when it is the window's width, [FOOT_GAP_DP] when it floats. */
    fun footGapDp(windowWidthDp: Int, maxWidthDp: Int = MAX_WIDTH_DP): Int = if (floats(windowWidthDp, maxWidthDp)) FOOT_GAP_DP else 0
}
