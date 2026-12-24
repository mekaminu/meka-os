package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Notifications says its rule once, behind the ⓘ, and keeps gold to Allow. */
class NotificationsPageTest {
    private val set = NotificationSettings()
    private val noDigests = set.copy(digestMinutes = emptyList())
    private val noQuiet = set.copy(quiet = set.quiet.copy(enabled = false))

    @Test
    fun theInfoSaysTheRuleOnceAndTrueToTheSettings() {
        val fold = NotificationsPageRules.info(set, mac = false)
        assertTrue(fold.startsWith(Governor.explainLine(set)), fold)
        listOf("so quiet in between is normal", "rounds up renewals", "Digest waits for the round-up", "App only never notifies")
            .forEach { assertTrue(it in fold, it) }
        assertEquals(fold, NotificationsPageRules.info(null, mac = false)) // not read yet: the defaults
        val all = listOf(set, noDigests, noQuiet, noQuiet.copy(digestMinutes = emptyList()))
        assertEquals(emptyList(), ScreenSenseRules.problems(all.flatMap { s -> listOf(true, false).map { NotificationsPageRules.info(s, it) } }))
    }

    @Test
    fun withBothDigestsOffNothingPromisesARoundUp() {
        val off = NotificationsPageRules.info(noDigests, mac = true)
        assertTrue("Digests are off" in off)
        assertTrue("Digest stays in the app while both digests are off" in off)
        assertFalse("waits for the round-up" in off)
        assertFalse("wait for the next digest" in off)
    }

    @Test
    fun theMacsInfoSaysWhatQuietHoursHoldBack() {
        val held = NotificationsPageRules.quietHeld(digestsOn = true)
        assertTrue(held in NotificationsPageRules.info(set, mac = true))
        assertFalse(held in NotificationsPageRules.info(set, mac = false)) // the Fold's sheet says it
        assertTrue(NotificationsPageRules.quietHeld(digestsOn = false) in NotificationsPageRules.info(noDigests, mac = true))
        assertFalse("quiet hours" in NotificationsPageRules.info(noQuiet, mac = true))
    }

    @Test
    fun onlyAllowIsGold() {
        assertTrue(NotificationsPageRules.ALLOW_IS_GOLD)
        assertFalse(NotificationsPageRules.CLOSE_IS_GOLD)
        assertFalse(NotificationsPageRules.TEST_IS_GOLD)
    }

    /** Week 9, A10 (g14 4): quiet hours share the digests' section; its label names both and is no row's own title. */
    @Test
    fun quietHoursAndTheDigestsShareOneLabelledSection() {
        val label = NotificationsPageRules.TIMING_LABEL
        assertTrue("quiet hours" in label.lowercase() && "digests" in label.lowercase(), label)
        val titles = listOf(NotifyQuietChoiceRules.QUIET_TITLE) +
            listOf(NotificationSettings.MIDDAY, NotificationSettings.EVENING).map { NotifyQuietChoiceRules.digestTitle(it) }
        titles.forEach { assertFalse(label.equals(it, ignoreCase = true), it) }
        assertEquals(16, NotificationsPageRules.CARD_PAD_DP)
    }

    /** Week 9, A11 (g14 3): why nothing arrives is the Alerts card's one line, not a loose red sentence saying the row again. */
    @Test
    fun whyNothingArrivesIsTheAlertsCardsLine() {
        assertTrue(NotificationsPageRules.OFF_IN_CARD)
        assertFalse(NotificationsPageRules.OFF_IS_RED)
        assertEquals("Android's settings block them, so nothing reaches this phone.", NotificationsPageRules.offCardLine(false, false, mac = false))
        assertEquals("Android's settings block them, so nothing reaches this phone.", NotificationsPageRules.offCardLine(false, true, mac = false))
        assertEquals("System Settings blocks them, so nothing reaches this Mac.", NotificationsPageRules.offCardLine(false, false, mac = true))
        assertEquals("Navilife posts nothing on this phone.", NotificationsPageRules.offCardLine(true, true, mac = false))
        assertEquals("Navilife posts nothing on this Mac.", NotificationsPageRules.offCardLine(true, true, mac = true))
        assertNull(NotificationsPageRules.offCardLine(true, false, mac = false))
        // It doesn't repeat what the row or the button already say.
        listOf(false to false, true to true).forEach { (allowed, off) ->
            val line = NotificationsPageRules.offCardLine(allowed, off, mac = false)!!
            assertFalse(NotifyRules.NOT_ALLOWED in line, line)
            assertFalse("Allow" in line, line)
            assertFalse("Off" in line, line)
        }
    }

    /** Week 9, A12 (g14 10): the ⓘ ran to 12 lines; it is two short paragraphs within the help's limit, every setting. */
    @Test
    fun theInfoIsAFewLinesForEverySetting() {
        val three = set.copy(digestMinutes = listOf(8 * 60, 12 * 60 + 30, 18 * 60))
        val all = listOf(set, three, noDigests, noQuiet, noQuiet.copy(digestMinutes = emptyList()))
        all.forEach { s ->
            listOf(true, false).forEach { mac ->
                val info = NotificationsPageRules.info(s, mac)
                assertTrue(LifePageRules.words(info) <= LifePageRules.INFO_MAX_WORDS, "${LifePageRules.words(info)}: $info")
                assertEquals(2, info.split(LifePageRules.PARAGRAPH).size, info)
            }
        }
        assertEquals(16, NotificationsPageRules.HELP_EXTRA_DP + 8)
    }
}
