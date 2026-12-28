package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChoiceRowFitTest {
    @Test
    fun aTitleThatWrapsOnlyBesideItsValueGoesOverIt() {
        assertTrue(ChoiceRowFit.stacks(beside = 2, alone = 1))
    }

    @Test
    fun aTitleThatFitsBesideItsValueStaysThere() {
        assertFalse(ChoiceRowFit.stacks(beside = 1, alone = 1))
    }

    @Test
    fun aTitleThatWrapsAsMuchOnItsOwnStaysBeside() {
        assertFalse(ChoiceRowFit.stacks(beside = 2, alone = 2))
    }
}
