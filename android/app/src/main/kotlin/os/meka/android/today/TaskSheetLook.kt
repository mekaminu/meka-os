package os.meka.android.today

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import os.meka.android.ask.litGold
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.lightCardEdge

/*
 * The task sheet's look (week 8, A15): its rows sit in cards, and Done is its one gold thing (core `TaskSheetGold`).
 */

/** The whole task sheet, its Done pill and one of its cards (screen tests). */
internal const val TASK_SHEET_TAG = "task-sheet"
internal const val TASK_SHEET_DONE_TAG = "task-sheet-done"
/** The foot's "All ticked · complete the task?" line over Done (walk-through 2026-12-20 A5; UI tests). */
internal const val TASK_SHEET_OFFER_TAG = "task-sheet-offer"
internal const val TASK_SHEET_CARD_TAG = "task-sheet-card"

/** The line under the task sheet's title (walk-through 2026-12-20 A9: it never repeats When's time). */
internal const val TASK_SHEET_META_TAG = "task-sheet-meta"

/** A link or a value on the sheet: gold only when [gold], else the strong ink. */
@Composable
internal fun sheetInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** A chosen chip's fill and its words: the strong ink with the page's colour on it, unless [gold]. */
@Composable
internal fun sheetChipFill(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

@Composable
internal fun sheetChipInk(gold: Boolean): Color = if (gold) Meka.colors.onAccent else Meka.colors.background

/** Marks what is drawn for the screen tests: gold or not. */
internal fun Modifier.goldMark(gold: Boolean): Modifier = semantics { litGold = gold }

/** A card on the sheet: the page's surface, with Light's edge; words start 16 dp in. */
@Composable
internal fun Modifier.sheetCard(): Modifier {
    val shape = RoundedCornerShape(MekaRadius.l)
    return fillMaxWidth().clip(shape).background(Meka.colors.surface).lightCardEdge(shape).padding(horizontal = MekaSpace.m)
}

/** A button that isn't the lead: outlined in the strong ink ([gold]: filled gold). */
@Composable
internal fun Modifier.sheetButton(gold: Boolean): Modifier {
    val shape = RoundedCornerShape(MekaRadius.pill)
    return if (gold) clip(shape).background(Meka.colors.accent) else clip(shape).border(1.dp, Meka.colors.textPrimary, shape)
}
