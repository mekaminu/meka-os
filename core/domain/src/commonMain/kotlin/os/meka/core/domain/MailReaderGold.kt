package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 slice 3 (g01 2, g02 2): the whole-email reader wore gold on every pill at its foot
 * (Reply, Done, Task, Not a scam…), on Show images and on a filled gold Close at the top, so the sheet opened over an
 * opened row with five or six gold things. The reader is for reading; nothing in it leads until he asks for something:
 *  - Close is the strong ink on a raised pill ([CLOSE_IS_GOLD]);
 *  - the card's answers follow the opened row's inks ([MailRowActionRules.ink]: strong, Junk it & block and Move to
 *    Trash critical), and Open in Gmail / Outlook stays the quiet way out;
 *  - Show images is the strong ink ([SHOW_IMAGES_IS_GOLD]);
 *  - the one gold is a confirmation the reader is waiting on: a tapped link's Open, or an attachment's "Open in another
 *    app" ([CONFIRM_IS_GOLD]); with neither asked, nothing in the reader is gold.
 */
object MailReaderGold {
    const val CLOSE_IS_GOLD = false
    const val SHOW_IMAGES_IS_GOLD = false
    const val CONFIRM_IS_GOLD = true

    /** How a reader answer for [a] is inked: the opened row's ink, never gold. */
    fun answerInk(a: MailRowAction): MailAnswerInk = MailRowActionRules.ink(a)

    /** How an answer passed in as [critical] or not is inked (the apps carry the flag, not the action). */
    fun answerInkNamed(critical: Boolean): MailAnswerInk = if (critical) MailAnswerInk.CRITICAL else MailAnswerInk.STRONG

    /**
     * How many gold things the reader draws: Close, Show images and the answers never; a tapped link's Open
     * ([linkAsked], only when it can be opened) and an attachment waiting for his yes ([attachmentAsked]) are each one.
     */
    fun goldCount(answers: List<MailRowAction>, imagesOffered: Boolean, linkAsked: Boolean, attachmentAsked: Boolean): Int =
        (if (CLOSE_IS_GOLD) 1 else 0) +
            (if (imagesOffered && SHOW_IMAGES_IS_GOLD) 1 else 0) +
            answers.count { answerInk(it) == MailAnswerInk.GOLD } +
            (if (CONFIRM_IS_GOLD && linkAsked) 1 else 0) +
            (if (CONFIRM_IS_GOLD && attachmentAsked) 1 else 0)
}
