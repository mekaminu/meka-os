package os.meka.android.work

import os.meka.android.designsystem.sheetEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchSquare
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MoneyTabs
import os.meka.android.designsystem.MotionMath

/** The tag the screen tests find Work mode's ⓘ sheets by. */
const val WORK_INFO_SHEET_TAG = "work-info-sheet"
/** Its Close, pinned beside the title, and the words that scroll under it. */
const val WORK_INFO_CLOSE_TAG = "work-info-close"
const val WORK_INFO_BODY_TAG = "work-info-body"

/**
 * A Work mode section's label with its ⓘ at the end (walk-through 2026-12-01 A18: the section's explanations sit
 * behind it, not on the page). The ⓘ is the glyph drawn small in a whole 48 × 48 target; [spoken] is what a screen
 * reader hears.
 */
@Composable
internal fun WorkSectionHead(label: String, spoken: String, tag: String, modifier: Modifier = Modifier, onInfo: () -> Unit) {
    val haptics = rememberMekaHaptics()
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
            modifier = Modifier.weight(1f).semantics { heading() })
        Text(
            MoneyTabs.INFO, style = MekaType.body, color = Meka.colors.textTertiary,
            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill))
                .clickable(role = Role.Button) { haptics.tick(); onInfo() }
                .semantics { contentDescription = spoken }.minTouchSquare().testTag(tag),
        )
    }
}

/**
 * What a Work mode ⓘ says: [title] on top, then [lines], the first as the lead. Motion: the sheet rises over a fading
 * scrim on the appear spring and falls back on the expand spring (reduced motion: a cross-fade); the scrim, Close or
 * Back closes it.
 */
@Composable
internal fun WorkInfoSheet(title: String, lines: List<String>, onClose: () -> Unit) {
    val reduced = Meka.reducedMotion
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, MekaMotion.appear(reduced)) }
    val close: () -> Unit = { scope.launch { rise.animateTo(0f, MekaMotion.expand(reduced)); onClose() } }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = rise.value }
                    .background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { close() } }
                    .semantics { contentDescription = "Close $title" },
            )
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .graphicsLayer {
                        alpha = rise.value
                        if (!reduced) translationY = (1f - rise.value) * 48.dp.toPx()
                    }
                    .sheetEdge()
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = 620.dp)
                    .navigationBarsPadding()
                    .padding(top = MekaSpace.xs, bottom = MekaSpace.m)
                    .testTag(WORK_INFO_SHEET_TAG),
            ) {
                // Walk-through 2026-12-06 A6 (g8 3): Spam protection's ⓘ ran off the bottom with its Close below the fold.
                // The title and Close are now one row that never scrolls; only the words under them do, and a soft fade
                // at the foot says there's more.
                Row(Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MekaType.nowTitle, color = Meka.colors.textPrimary,
                        modifier = Modifier.weight(1f).semantics { heading() })
                    // Week 9, A15: Close in the one strong ink (PageCloseRules), never gold.
                    Text("Close", style = MekaType.metaStrong, color = if (os.meka.core.domain.PageCloseRules.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button, onClick = close)
                            .minTouch().padding(horizontal = MekaSpace.m).testTag(WORK_INFO_CLOSE_TAG))
                }
                val scroll = rememberScrollState()
                Box(Modifier.weight(1f, fill = false)) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = MekaSpace.m).testTag(WORK_INFO_BODY_TAG),
                        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                    ) {
                        lines.forEachIndexed { i, l ->
                            Text(LoneWordGlue.kept(l), style = if (i == 0) MekaType.body else MekaType.caption,
                                color = if (i == 0) Meka.colors.textPrimary else Meka.colors.textSecondary)
                        }
                    }
                    if (scroll.canScrollForward) {
                        val surface = Meka.colors.surface
                        Box(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(MekaSpace.l)
                                .background(Brush.verticalGradient(listOf(surface.copy(alpha = 0f), surface))),
                        )
                    }
                }
            }
        }
    }
}
