package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
        listOf("so quiet in between is normal", "one quiet round-up", "Heads-up comes at the time", "Digest waits for the round-up", "App only is never a notification", "sends anything for you")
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
        val held = NotifyRules.quietNote(digestsOn = true)
        assertTrue(held in NotificationsPageRules.info(set, mac = true))
        assertFalse(held in NotificationsPageRules.info(set, mac = false)) // the Fold's sheet says it
        assertFalse("quiet hours" in NotificationsPageRules.info(noQuiet, mac = true))
    }

    @Test
    fun onlyAllowIsGold() {
        assertTrue(NotificationsPageRules.ALLOW_IS_GOLD)
        assertFalse(NotificationsPageRules.CLOSE_IS_GOLD)
        assertFalse(NotificationsPageRules.TEST_IS_GOLD)
    }
}
