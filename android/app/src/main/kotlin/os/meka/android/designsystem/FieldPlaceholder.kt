package os.meka.android.designsystem

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** The tag on a field's placeholder, so a test can find where its words start. */
const val FIELD_PLACEHOLDER_TAG = "field-placeholder"

/** How far a focused field's placeholder sits right of the caret's line: the 2 dp caret and a 2 dp gap. */
val CaretClear = 4.dp

/**
 * An empty field's grey placeholder. While the field has focus the caret blinks at its start, so the words move
 * [CaretClear] to the right and the caret sits before them, never on the first letter (walk-through week 5, A22:
 * Ask's gold caret sat on the "S" of "Search everything…").
 */
@Composable
fun FieldPlaceholder(text: String, focused: Boolean, modifier: Modifier = Modifier) {
    Text(
        text, style = MekaType.body, color = Meka.colors.textTertiary,
        modifier = modifier.padding(start = if (focused) CaretClear else 0.dp).testTag(FIELD_PLACEHOLDER_TAG),
    )
}
