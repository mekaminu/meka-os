package os.meka.android.designsystem

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.junit.After
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * Type pass slice 4's preview (docs/reviews/2027-01-type-pass.md): the app draws today's steps until Meka says yes to
 * the before/after shots; [TypeLook.preview] draws the approved look's (meta 14, body 16, label 11, greeting 28, one
 * label style, buttons 16 semibold), and tokens without a look value never change.
 */
class TypeLookTest {
    @After
    fun off() { TypeLook.preview = false }

    @Test
    fun theAppDrawsTodaysStepsUntilTheLookLands() {
        assertFalse(TypeLook.preview)
        assertEquals(17.sp, MekaType.body.fontSize)
        assertEquals(15.sp, MekaType.itemMeta.fontSize)
        assertEquals(12.sp, MekaType.sectionLabel.fontSize)
        assertEquals(34.sp, MekaType.greeting.fontSize)
        assertEquals(19.sp, MekaType.itemTitle.fontSize)
    }

    @Test
    fun thePreviewDrawsTheLooksSteps() {
        TypeLook.preview = true
        assertEquals(16.sp, MekaType.body.fontSize)
        assertEquals(14.sp, MekaType.itemMeta.fontSize)
        assertEquals(14.sp, MekaType.metaStrong.fontSize)
        assertEquals(11.sp, MekaType.sectionLabel.fontSize)
        assertEquals(28.sp, MekaType.greeting.fontSize)
        assertEquals(FontWeight(700), MekaType.greeting.fontWeight)
        // Buttons: the look's filled button, 16 semibold.
        assertEquals(16.sp, MekaType.itemTitle.fontSize)
        assertEquals(FontWeight(600), MekaType.itemTitle.fontWeight)
        // One label style: the card label reads as the section label.
        assertEquals(MekaType.sectionLabel.fontSize, MekaType.cardLabel.fontSize)
        assertEquals(MekaType.sectionLabel.fontWeight, MekaType.cardLabel.fontWeight)
        assertEquals(0.08.em, MekaType.cardLabel.letterSpacing)
        // The roles already on the look's steps don't move.
        assertEquals(16.sp, MekaType.rowTitle.fontSize)
        assertEquals(17.sp, MekaType.cardTitle.fontSize)
        assertEquals(28.sp, MekaType.pageTitle.fontSize)
    }
}
