package os.meka.core.domain

/**
 * Whether a choice row's title goes over what's chosen rather than beside it (found and fixing week 10, A7, g10 8: on
 * the cover, Study's "When you can study" beside "Train mornings +1" read "When you / can study"). Beside the value the
 * title has less room; when that costs it a line it wouldn't need on its own, the row stacks, so the title keeps the
 * row's width and the value reads under it. A title that wraps as much on its own stays beside. Non-AI, pure.
 */
object ChoiceRowFit {
    /** [beside]: the title's lines in the room left beside the value; [alone]: its lines across the row. */
    fun stacks(beside: Int, alone: Int): Boolean = beside > alone
}
