package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** Found and fixing, week 8, A15: Setup's one gold button is the next step this device can do. */
class SetupGoldTest {
    private fun step(key: String, state: SetupState = SetupState.TODO, fix: SetupFix? = SetupFix.CALENDARS) =
        SetupStep(key, key, "line", state, fix, fix?.let { "Fix" })

    private fun view(vararg steps: SetupStep) =
        SetupView(listOf(SetupSection("A", steps.take(2)), SetupSection("B", steps.drop(2))), 0, 0, 0, "", null, 0L)

    @Test
    fun theFirstStepToDoWithAButtonLeads() {
        // Done, then one only he can do by hand (no button), then the first Navilife can open, in the next section.
        val v = view(step("done", SetupState.DONE), step("forwarding", fix = null), step("family", fix = SetupFix.WORK), step("voice", fix = SetupFix.VOICE))
        assertEquals("family", SetupGold.lead(v, mac = false))
        assertEquals("family", SetupGold.lead(v, mac = true))
    }

    @Test
    fun theMacPassesOverThePhonesOwnSettings() {
        val v = view(
            step("access", fix = SetupFix.NOTIFICATION_ACCESS), step("role", fix = SetupFix.CALL_ROLE),
            step("battery", fix = SetupFix.BATTERY), step("saver", fix = SetupFix.SCREEN_SAVER), step("recovery", fix = SetupFix.RECOVERY),
        )
        assertEquals("access", SetupGold.lead(v, mac = false))
        assertEquals("recovery", SetupGold.lead(v, mac = true))
    }

    @Test
    fun nothingLeadsOnceAllIsDoneOrOnlyUnread() {
        assertNull(SetupGold.lead(view(step("a", SetupState.DONE), step("b", SetupState.LATER)), mac = false))
        assertNull(SetupGold.lead(view(step("a", SetupState.UNKNOWN)), mac = false))
        assertNull(SetupGold.lead(view(step("phone", fix = SetupFix.BATTERY)), mac = true))
    }

    @Test
    fun nothingElseIsGold() = assertFalse(SetupGold.anyGoldBesideLead())
}
