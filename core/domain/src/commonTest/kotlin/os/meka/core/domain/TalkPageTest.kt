package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Settings → Talk is a card per thing he can set; the help is behind the ⓘ or in a sheet. */
class TalkPageTest {
    private fun fold(held: Boolean, wakeAvailable: Boolean = true): List<TalkCard> {
        val v = TalkStartRules.setup(mac = false, assistantHeld = held, samsung = true)
        return TalkPageRules.cards(
            listOf(v.sections.first(), TalkOnOpenRules.section(false), HelloWakeRules.section(true, mac = false, available = wakeAvailable), BargeInRules.section(true)) +
                v.sections.drop(1),
        )
    }

    private fun mac(taken: Boolean) = TalkPageRules.cards(
        WelcomeBackRules.macSetup(
            TalkAnywhereRules.macSetup(anywhere = true, taken = taken, listenOnOpen = true, talkOver = false),
            wake = false, wakeAvailable = true, welcome = true,
        ).sections,
    )

    @Test
    fun theFoldShowsTheSideButtonAndItsThreeSwitchesOnly() {
        val cards = fold(held = false)
        assertEquals(listOf("Side button", TalkOnOpenRules.LABEL, HelloWakeRules.LABEL, BargeInRules.LABEL), cards.map { it.title })
        assertEquals(listOf(null, "Off", "On", "On"), cards.map { it.row?.value })
        // Setting up the side button is something to do, so its steps and button stay; a switch has one line.
        assertEquals("Open default apps", cards[0].action)
        assertEquals(2, cards[0].steps.size)
        assertTrue(cards.drop(1).all { it.steps.isEmpty() && it.action == null })
        assertEquals("Opening Navilife shows Today and waits for you.", cards[1].line)
        assertTrue(cards.none { it.line.startsWith("On:") || it.line.startsWith("Off:") })
    }

    @Test
    fun onceSetUpTheSideButtonIsOneLineAndTheBixbyTipMovesBehindTheInfo() {
        val side = fold(held = true).first()
        assertNull(side.action)
        assertTrue(side.steps.isEmpty())
        assertTrue(TalkPageRules.info(mac = false, samsungAssistant = true).endsWith(TalkPageRules.BIXBY_TIP))
        assertFalse("Bixby" in TalkPageRules.info(mac = false))
    }

    @Test
    fun aPhoneWithoutOnDeviceSpeechSaysSoAndNotHowItListens() {
        val wake = fold(held = true, wakeAvailable = false).single { it.title == HelloWakeRules.LABEL }
        assertNull(wake.row)
        assertNull(wake.action)
        assertTrue(wake.steps.isEmpty())
        assertTrue("can't recognise speech" in wake.line)
    }

    @Test
    fun theMacShowsItsFiveSwitchesAndKeepsTheStepThatFreesOptionSpace() {
        val cards = mac(taken = false)
        assertEquals(
            listOf(TalkAnywhereRules.LABEL, TalkOnOpenRules.LABEL, HelloWakeRules.LABEL, WelcomeBackRules.LABEL, BargeInRules.LABEL),
            cards.map { it.title },
        )
        assertTrue(cards.all { it.row != null && it.steps.isEmpty() && it.action == null })
        assertEquals(listOf(TalkAnywhereRules.TAKEN_FIX), mac(taken = true).first().steps)
    }

    @Test
    fun theInfoHoldsWhatTheHelpSectionsSaid() {
        val info = TalkPageRules.info(mac = false)
        listOf("headphones", "in the car", "widget", "bedside clock", "notification never does", "tapped yes", "Undo").forEach { assertTrue(it in info, it) }
        val mac = TalkPageRules.info(mac = true)
        listOf("⌥Space", "Edit menu", "clicked yes", "Undo").forEach { assertTrue(it in mac, it) }
        assertFalse("tap" in mac)
    }

    @Test
    fun everySwitchSaysHowItWorksInItsOwnSheet() {
        val both = listOf(TalkOnOpenRules.LABEL, HelloWakeRules.LABEL, BargeInRules.LABEL)
        for (label in both) assertTrue(assertNotNull(TalkPageRules.how(label, mac = false)) in TalkChoiceRules.sheet(label, true, mac = false)!!.note)
        for (label in both + TalkAnywhereRules.LABEL + WelcomeBackRules.LABEL) {
            assertTrue(assertNotNull(TalkPageRules.how(label, mac = true)) in TalkChoiceRules.sheet(label, false, mac = true)!!.note)
        }
        assertTrue("never sent anywhere, never kept" in TalkPageRules.how(HelloWakeRules.LABEL, mac = false)!!)
        assertNull(TalkPageRules.how("Side button", mac = false))
        // The sheet says once that turning it on asks for the microphone.
        assertEquals(1, TalkChoiceRules.sheet(HelloWakeRules.LABEL, false, mac = false)!!.note.split("microphone").size - 1)
    }

    @Test
    fun onlyTheSetUpButtonIsGold() {
        assertTrue(TalkPageRules.SET_UP_IS_GOLD)
        assertFalse(TalkPageRules.CLOSE_IS_GOLD)
        assertFalse(TalkPageRules.UNDO_IS_GOLD)
    }

    /** Week 9 A12 (g17 12): Talk's ⓘ ran to 11 lines and a switch's sheet note to six; each is now a few. */
    @Test
    fun theHelpIsAFewLinesNotAPage() {
        for (mac in listOf(false, true)) for (samsung in listOf(false, true)) {
            val words = LifePageRules.words(TalkPageRules.info(mac, samsung))
            assertTrue(words <= LifePageRules.INFO_MAX_WORDS, "mac=$mac samsung=$samsung: the ⓘ has $words words")
        }
        val labels = listOf(TalkOnOpenRules.LABEL, HelloWakeRules.LABEL, BargeInRules.LABEL, TalkAnywhereRules.LABEL, WelcomeBackRules.LABEL)
        for (mac in listOf(false, true)) for (label in labels) for (on in listOf(true, false)) {
            val note = TalkChoiceRules.sheet(label, on, mac)?.note ?: continue
            val words = LifePageRules.words(note)
            assertTrue(words <= LifePageRules.NOTE_MAX_WORDS, "mac=$mac $label: the note has $words words: $note")
            assertEquals(emptyList(), ScreenSenseRules.problems(listOf(note)), note)
        }
        // Still says what matters: the noisy room, where the words go, what Talk over keeps, the microphone once.
        assertTrue("Too noisy" in TalkChoiceRules.sheet(TalkOnOpenRules.LABEL, false, mac = false)!!.note)
        assertTrue("Notifications never start listening" in TalkChoiceRules.sheet(TalkOnOpenRules.LABEL, false, mac = true)!!.note)
        assertTrue(HelloWakeRules.LISTENING_LINE in TalkChoiceRules.sheet(HelloWakeRules.LABEL, false, mac = true)!!.note)
    }
}
