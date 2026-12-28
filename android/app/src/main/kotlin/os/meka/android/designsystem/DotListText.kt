package os.meka.android.designsystem

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.material3.Text
import os.meka.core.domain.DotBreak
import os.meka.core.domain.LoneWordGlue

/**
 * A " · " summary line that wraps at a dot and drops it (walk-through 2026-11-22, A22: Setup's head ended a line on
 * "6 come later ·", Activity's on "1 reminder (1 digest) ·"). Laid by [DotBreak] with this text's own measure at the
 * width it is given; a line that fits reads exactly as [glue] makes it. Screen readers hear the plain line ([spoken]
 * false where a row around it already says its whole line, as Week ahead's rows do). [textModifier] goes on the drawn
 * text itself (a test tag or a spoken line a screen test reads from the text's own node).
 */
@Composable
fun DotListText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    glue: (String) -> String = LoneWordGlue::measured,
    maxLines: Int = Int.MAX_VALUE,
    textAlign: TextAlign? = null,
    overflow: TextOverflow = TextOverflow.Clip,
    spoken: Boolean = true,
    textModifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val width = constraints.maxWidth
        val laid = remember(text, width, style, maxLines) {
            if (width == Constraints.Infinity) glue(text)
            else DotBreak.laidWithin(text, { measurer.measure(it, style, constraints = Constraints(maxWidth = width)).lineCount }, glue, maxLines)
        }
        val said = DotBreak.plain(laid)
        Text(laid, style = style, color = color, maxLines = maxLines, textAlign = textAlign, overflow = overflow,
            modifier = textModifier.then(if (spoken && laid.contains(DotBreak.BREAK)) Modifier.semantics { contentDescription = said } else Modifier))
    }
}

/**
 * [DotListText] for a place that asks its children for intrinsic sizes (a row of tiles at `IntrinsicSize.Min`), where
 * BoxWithConstraints can't go: the line fills its width, reads as [glue] makes it until that width is known, then is
 * laid at its dots for it (walk-through 2026-11-22, A22: the Gifts tile's "Sam's / birthday · Tue 3 Nov").
 */
@Composable
fun DotListLine(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    glue: (String) -> String = LoneWordGlue::measured,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    val measurer = rememberTextMeasurer()
    var width by remember { mutableIntStateOf(0) }
    val laid = remember(text, width, style, maxLines) {
        if (width <= 0) glue(text)
        else DotBreak.laidWithin(text, { measurer.measure(it, style, constraints = Constraints(maxWidth = width)).lineCount }, glue, maxLines)
    }
    val spoken = DotBreak.plain(laid)
    Text(laid, style = style, color = color, maxLines = maxLines, overflow = overflow,
        modifier = modifier.fillMaxWidth().onSizeChanged { if (it.width != width) width = it.width }
            .then(if (laid.contains(DotBreak.BREAK)) Modifier.semantics { contentDescription = spoken } else Modifier))
}

/**
 * A title laid by [LoneWordGlue.eased] for the width it is drawn at (walk-through 2026-12-01, A20: the Brief's and the
 * Agenda's "Quarterly planning with / the design / and engineering leads"): its small words stay held to the next one
 * until a hold would cost the title a whole extra line, then it wraps where plain words would. Reads as
 * [LoneWordGlue.kept] until its width is known.
 */
@Composable
fun EasedText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, clauses: Boolean = false) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val width = constraints.maxWidth
        val laid = remember(text, width, style, clauses) {
            val count = { s: String -> measurer.measure(s, style, constraints = Constraints(maxWidth = width)).lineCount }
            if (width == Constraints.Infinity) LoneWordGlue.kept(text)
            // Found and fixing week 10, A7 slice 12 (g03 8): a choice row's title breaks before its clause
            // ("Mark an email read / when I open it"), never just after its lead word.
            else if (clauses) LoneWordGlue.clauseEased(text, count)
            else LoneWordGlue.eased(text, count)
        }
        Text(laid, style = style, color = color)
    }
}

/**
 * A body line laid by [LoneWordGlue.filled] for the width it is drawn at (found and fixing week 9, A5, g12 5: Working
 * on's "Done so far: Find fencing / firms near home"): a hold lets go when the line above has room for the word, while
 * the last line keeps two words. Reads as [LoneWordGlue.kept] until its width is known.
 */
@Composable
fun FilledText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val width = constraints.maxWidth
        val laid = remember(text, width, style) {
            if (width == Constraints.Infinity) LoneWordGlue.kept(text)
            else LoneWordGlue.filled(text) { measurer.measure(it, style, constraints = Constraints(maxWidth = width)).lineCount }
        }
        Text(laid, style = style, color = color)
    }
}

/**
 * A toast or undo line (found and fixing week 9, A13, g01 12 / g19 17): as written when it fits one line; when it wraps,
 * laid at its dots with the thing it names held whole ([os.meka.core.domain.UndoLineRules]), so the cover never reads
 * "Removed Travel / insurance from To pack". Screen readers hear the plain line. [textModifier] goes on the text itself.
 */
@Composable
fun ToastText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val width = constraints.maxWidth
        val laid = remember(text, width, style) {
            if (width == Constraints.Infinity) text
            else os.meka.core.domain.UndoLineRules.laid(text) { measurer.measure(it, style, constraints = Constraints(maxWidth = width)).lineCount }
        }
        Text(laid, style = style, color = color,
            modifier = textModifier.then(if (laid != text) Modifier.semantics { contentDescription = DotBreak.plain(laid) } else Modifier))
    }
}
