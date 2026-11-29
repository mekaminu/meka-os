package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import kotlinx.datetime.TimeZone
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.today.CoverPill
import os.meka.android.today.UnopenedOfferSection
import os.meka.core.domain.MailUnopenedCard
import os.meka.core.domain.MailUnopenedRow
import os.meka.core.domain.MailUnopenedRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Walk-through 2026-11-22 A21: Needs you's card pills (a request's Add · Change · No, the triage and group-digest
 * pills, the school-cover answer and Not opened's Keep) were their words plus 8 dp above and below, about 36 dp to hit.
 * Each now takes a whole 48 dp tap but keeps its drawn pill and its height in the card, so nothing under it moves; a tap
 * near the target's top edge, outside the drawn pill, still acts. Invented senders only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class, qualifiers = ScreenShots.COVER)
class NeedsYouPillTargetsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun aCardPillIsAWholeTargetInPlace() {
        compose.setContent {
            var taps by remember { mutableStateOf(0) }
            MekaTheme {
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(16.dp)) {
                    Box(Modifier.testTag("line")) { CoverPill("I'm home", filled = true) { taps++ } }
                    Text("Below · $taps", Modifier.testTag("below"))
                }
            }
        }
        compose.waitForIdle()
        val name = "CoverPill"
        val target = hasText("I'm home") and hasClickAction()
        ScreenShots.assertTallTarget(compose, name, target)
        val d = compose.density.density
        val line = compose.onNodeWithTag("line").fetchSemanticsNode()
        if (line.size.height / d >= 40f) fail("$name: the pill takes ${line.size.height / d} dp of the card; it should keep its own height")
        val below = compose.onNodeWithTag("below").fetchSemanticsNode()
        if (below.boundsInRoot.top < line.boundsInRoot.bottom - 0.5f) fail("$name: Below starts inside the pill")
        val node = compose.onNode(target)
        if (node.fetchSemanticsNode().boundsInRoot.top >= line.boundsInRoot.top - 1f) fail("$name: the target doesn't reach above the pill")
        node.performTouchInput { click(Offset(centerX, 2f * d)) }
        compose.waitForIdle()
        compose.onNodeWithText("Below · 1").assertExists()
    }

    @Test
    fun notOpenedsKeepIsAWholeTarget() {
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(5), timeZone = { TimeZone.of("Europe/London") }, nowMs = { 0L },
        )
        val rows = (1..3).map { MailUnopenedRow("s$it", "Shop $it", "4 emails · none opened") }
        val card = MailUnopenedCard(
            title = MailUnopenedRules.TITLE, headline = "Unsubscribe from 3?", unsubscribeLabel = "Unsubscribe from 3",
            note = MailUnopenedRules.NOTE, rows = rows, moreRows = emptyList(),
            showAllLabel = null, moreLine = null,
            ids = rows.map { it.id }, spoken = "Not opened in 30 days. Unsubscribe from 3?",
        )
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(16.dp)) {
                    UnopenedOfferSection(card, core, undo = { _, _ -> })
                }
            }
        }
        compose.waitForIdle()
        ScreenShots.assertTallTarget(compose, "Unopened Keep",
            hasContentDescription("${MailUnopenedRules.KEEP} Shop 1", substring = true) and hasClickAction())
        ScreenShots.assertTallTarget(compose, "Unopened Unsubscribe",
            hasContentDescription("Unsubscribe from 3:", substring = true) and hasClickAction())
    }
}
