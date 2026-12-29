package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.LitGoldKey
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.today.MailReaderAction
import os.meka.android.today.MailReaderSheet
import os.meka.core.domain.MailAttachmentRow
import os.meka.core.domain.MailAttachmentRules
import os.meka.core.domain.MailReaderRules
import os.meka.core.domain.MailReaderView
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * Found and fixing, week 9, A15 slice 3 (g01 2, g02 2): the whole-email reader opens with nothing gold: Close, Show
 * images, Reply, Done, Task are in the strong ink, Junk it & block critical; an attachment waiting for his yes is its one
 * gold. Week 10 A10 (g02 2): a two-line email's body card is as tall as its words, the answers straight under it.
 * Invented names (rule 13). Saved under `needs-you/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MailReaderGoldScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun turns(ms: Long = 1_500L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private val view = MailReaderView(
        from = "Sam Taylor", fromAddress = "sam@example.com", toLine = "To: you", ccLine = null,
        whenLine = "Tue 10:42", account = "Personal", subject = "Saturday's match kit",
        page = null, text = "Hi, can you bring the spare kit on Saturday? Thanks, Sam",
        attachments = listOf(MailAttachmentRow("kit-list.xlsx", "Spreadsheet · 12 KB", 0, MailAttachmentRules.SYSTEM)),
        attachmentsLine = "1 attachment", imagesLine = "2 pictures hidden to stop tracking", canShowImages = true,
        note = "Read from your Personal mail just now", problem = null, spoken = "Email from Sam Taylor",
    )

    private fun reader(theme: ThemeChoice, name: String) {
        ThemeChoice.save(ApplicationProvider.getApplicationContext<ShotApplication>(), theme)
        compose.mainClock.autoAdvance = false
        val answers = listOf(
            MailReaderAction("Reply", "Reply to Sam") {},
            MailReaderAction("Done", "Done with Sam's email") {},
            MailReaderAction("Task", "Make a task") {},
            MailReaderAction("Junk it & block", "Junk it and block Sam", critical = true) {},
        )
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    MailReaderSheet(
                        load = { view }, actions = answers, openLabel = "Open in Gmail", onOpenInMail = {},
                        openAttachment = { _, _ -> error("not fetched in this shot") }, onClose = {},
                    )
                }
            }
        }
        turns()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "mail-reader-$name"))
        // Week 10 A10 (g02 2): a two-line email's body is a card as tall as its words, not a sheet-tall empty box.
        val body = compose.onNodeWithTag("mail-reader-body", useUnmergedTree = true).getUnclippedBoundsInRoot()
        if ((body.bottom - body.top) > 180.dp) fail("$name: the two-line email's body card is ${(body.bottom - body.top)} tall")
        val reply = compose.onNode(hasText("Reply"), useUnmergedTree = true).getUnclippedBoundsInRoot()
        if (reply.top - body.bottom > 200.dp) fail("$name: the answers sit ${reply.top - body.bottom} under the email's words")
        fun marked(gold: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()
        if (marked(true).isNotEmpty()) fail("$name: ${marked(true).size} gold things in the reader before anything is asked")
        // Close, Show images, Reply, Done, Task are marked and not gold (Junk it & block is critical, so never gold either).
        if (compose.onAllNodes(hasTestTag("mail-reader-close") and SemanticsMatcher.expectValue(LitGoldKey, false), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: Close isn't marked for the gold check")
        listOf(MailReaderRules.SHOW_IMAGES, "Reply", "Done", "Task").forEach { label ->
            if (compose.onAllNodes(hasText(label) and SemanticsMatcher.expectValue(LitGoldKey, false), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                fail("$name: $label isn't marked as plain ink")
        }
        // An attachment for another app waits for his yes: its Open is the reader's one gold.
        compose.onNode(hasContentDescription("Open kit-list.xlsx, Spreadsheet · 12 KB"), useUnmergedTree = false).performClick()
        turns(800)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "mail-reader-$name-confirm"))
        assertEquals(1, marked(true).size, "$name: the attachment's Open isn't the reader's one gold")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun readerDark() = reader(ThemeChoice.DARK, "cover-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun readerLight() = reader(ThemeChoice.LIGHT, "cover-light")
}
