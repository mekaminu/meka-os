package os.meka.android.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.MekaType
import os.meka.android.screens.ShotApplication
import os.meka.core.domain.DecisionCard
import os.meka.core.domain.DecisionEffect
import os.meka.core.domain.DecisionKind
import os.meka.core.domain.NeedsYouStackRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random

/**
 * The type pass, slice 5d part 1 (docs/reviews/2027-01-type-pass.md): Needs you named itself at 34 sp like Today's
 * greeting (its approved mockup draws 26 bold), a stack card's title was the 26 sp Up next step and the junk review's
 * senders were 19 sp medium. Now the page's name is `pageTitle` as every other page, a stack card's title `nowTitle`
 * as a sheet's, and the junk review names itself `pageTitle`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class NeedsYouTypeTest {
    @get:Rule
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private fun core() = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(17), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private val card = DecisionCard(
        id = NeedsYouStackRules.LISTS_ID, kind = DecisionKind.LISTS, title = "From your lists", why = "1 renewal due",
        taskId = null, yesLabel = "Go through", laterLabel = "Later", openLabel = "Open Lists",
        yes = DecisionEffect.OPEN_LISTS, later = DecisionEffect.SET_ASIDE, open = DecisionEffect.OPEN_LISTS, urgent = false,
    )

    private fun styleOf(text: String): TextStyle {
        val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style
    }

    private fun assertRole(what: String, role: TextStyle, s: TextStyle) {
        assertEquals("$what's size", role.fontSize, s.fontSize)
        assertEquals("$what's weight", role.fontWeight, s.fontWeight)
    }

    @Test
    fun needsYouNamesItselfWithThePageTitleAndAStackCardWithASheetsTitle() {
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize()) {
                    Column {
                        NeedsYouHeader("1 to decide", showClear = false, onClear = {})
                        DecisionStackView(listOf(card), onMove = { _, _ -> })
                    }
                }
            }
        }
        compose.waitForIdle()
        assertRole("Needs you's title", MekaType.pageTitle, styleOf("Needs you"))
        assertRole("A stack card's title", MekaType.nowTitle, styleOf("From your lists"))
        assertRole("A stack card's why", MekaType.itemMeta, styleOf("1 renewal due"))
    }

    @Test
    fun theJunkReviewNamesItselfWithThePageTitle() {
        val core = core()
        compose.setContent {
            MekaTheme { Box(Modifier.fillMaxSize()) { JunkReviewPane(core, "no-such-card", undo = { _, _ -> }, onClose = {}) } }
        }
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Nothing left to approve", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertRole("The junk review's title", MekaType.pageTitle, styleOf("Review"))
    }
}
