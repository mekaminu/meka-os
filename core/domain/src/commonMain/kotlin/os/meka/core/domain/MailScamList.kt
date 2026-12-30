package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.fv

/**
 * A possible scam isn't mail to answer (Meka 2026-11-18 23:34, Needs you screenshot: "Possible scam · CMC Invest" sat
 * under Mail to answer; and 2026-11-19 00:52, the same email had become a task). An email Navilife flags as a possible
 * scam ([MailScamRules.scamLine] on its warning) leaves Mail to answer, the ten-minute inbox and every "n emails need
 * you" count, and waits instead in its own **Possible scams to check** box ([NeedsYouGroup.SCAMS]; walk-through
 * 2026-12-06 A3: it was inside the Mail tidied today box), counted as waiting on him (the header's own "1 possible scam", the foot),
 * never as tidied.
 * Tapped, its row opens on **Junk it & block** (Junk, and the sender's later emails to Trash) · **Move to Trash** (just
 * this email, no block; [MailScamTrashRules]) · **Not a scam** · Done.
 * Not a scam puts it back with the mail to answer. Non-AI and pure; nothing here moves or sends anything.
 */
object MailScamListRules {
    const val TITLE = "Possible scams to check"

    /** The box's lead line over the rows: why they're here and not under Mail to answer. */
    const val LEAD = "Not answered here · Junk it & block, Move to Trash, or Not a scam if it's real"

    /** True when [i] is a possible scam he hasn't said is real: out of Mail to answer, into the tidied box. */
    fun possibleScam(i: MailItem): Boolean = MailScamRules.scamLine(i.warning) && !MailNotScamRules.notScam(i)

    /** [items] less the possible scams: what Mail to answer, the ten-minute inbox and its counts go through. */
    fun toAnswer(items: List<MailItem>): List<MailItem> =
        if (items.none(::possibleScam)) items else items.filterNot(::possibleScam)

    /**
     * Walk-through 2026-12-06 A3 (g1a 5): opened under its thin row, which already says "Possible scam" in red inside
     * the Possible scams to check box, the warning gives only why: "Sent from mail-x.com, not paypal.com" for
     * "⚠ Possible scam · sent from mail-x.com, not paypal.com". Any other line (a real company's "log in yourself")
     * is kept as it is.
     */
    fun whyLine(warning: String): String {
        val prefix = "⚠ ${NeedsYouGroupRules.SCAM_FLAG} · "
        if (!warning.startsWith(prefix)) return warning
        val why = warning.removePrefix(prefix).trim()
        return if (why.isEmpty()) warning else why.replaceFirstChar { it.uppercaseChar() }
    }

    /** "1 possible scam to check" / "3 possible scams to check". */
    fun headline(n: Int): String = if (n == 1) "1 possible scam to check" else "$n possible scams to check"

    /**
     * The Possible scams to check box's peek while closed: the senders ("CMC Invest, PayPal + 1"), as the box's title
     * and count already say what they are; null when there are none.
     */
    fun boxPeek(card: MailNeedsCard?): String? {
        val names = card?.every.orEmpty().map { it.from }.distinct()
        if (names.isEmpty()) return null
        return names.take(2).joinToString(", ") + if (names.size > 2) " +${names.size - 2}" else ""
    }

    /** "Possible scam · CMC Invest" / "2 possible scams · CMC Invest, PayPal" for a line that stands alone. */
    fun peek(card: MailNeedsCard?): String? {
        val rows = card?.every.orEmpty()
        if (rows.isEmpty()) return null
        val names = rows.map { it.from }.distinct()
        val shown = names.take(2).joinToString(", ") + if (names.size > 2) " +${names.size - 2}" else ""
        return if (rows.size == 1) "${NeedsYouGroupRules.SCAM_FLAG} · $shown" else "${rows.size} possible scams · $shown"
    }

    /**
     * The possible scams waiting, as rows the Mail to answer box already knows how to draw (each with "Possible scam"
     * and its scam answers), newest first; null when there are none.
     */
    fun card(items: List<MailItem>, nowMs: Long, cal: LocalCalendar): MailNeedsCard? {
        val scams = items.filter(::possibleScam)
        if (scams.isEmpty()) return null
        val card = MailNeedsRules.card(scams, nowMs, cal) ?: return null
        return card.copy(title = TITLE, headline = headline(card.count), replyLine = null, moreLine = null)
    }

    /**
     * The tidied box's count: today's tidies only (walk-through 2026-12-01, A6: the scam sat under "Mail tidied today 1"
     * with the green done count while the header and the Mail chip left it out and the foot said it still waited on
     * him). A possible scam isn't tidied yet, so it is never in this number; it is counted where it waits instead: the
     * header's "1 possible scam" ([NeedsYouGroupRules.subtitle]), the Mail chip ([mailChip]) and the foot's line.
     */
    @Suppress("UNUSED_PARAMETER")
    fun tidiedCount(tidiedToday: Int, scams: MailNeedsCard?): Int = tidiedToday

    /**
     * The Mail chip's number: the mail to answer, the same figure as the header's "6 mail" and Mail to answer's 6
     * (found and fixing week 8, A4, g1b 1: the open Fold's chip said "Mail 7" beside both, the scam added in). The
     * possible scams still show under the chip, and the header counts them on their own ("1 possible scam").
     */
    @Suppress("UNUSED_PARAMETER")
    fun mailChip(toAnswer: Int, scams: Int): Int = toAnswer

    /** "1 possible scam" / "2 possible scams" for the header's summary. */
    fun short(n: Int): String = if (n == 1) "1 possible scam" else "$n possible scams"

    /**
     * Junk & scams' tile says the possible scams waiting aloud, but its number stays today's tidied junk (A6: a scam
     * still to check is never counted as tidied, so the tiles still add up to the "tidied" figure).
     */
    fun withScams(tiles: List<NeedsYouMailTile>, scams: MailNeedsCard?): List<NeedsYouMailTile> {
        val n = scams?.count ?: 0
        if (n == 0) return tiles
        return tiles.map { t ->
            if (t.kind != TidiedKind.JUNK.id) t else t.copy(spoken = "${t.spoken}. ${headline(n)}, shown below")
        }
    }
}

/**
 * Scam email never a task, slice 3 (Meka 2026-11-18 23:34: a possible scam "must open on tap with Not a scam · Trash ·
 * Block"): **Move to Trash** on a possible scam's row and in the reader's scam answers. It is a Done whose email the
 * server moves to Gmail's/Outlook's Trash (kept there 30 days, never deleted for good) instead of Archive, and the
 * sender is left alone (no block, no keep). Undo brings it back like any Done. Non-AI and pure.
 */
object MailScamTrashRules {
    const val TRASH = MailTidiedAskRules.TRASH

    /** What an app writes on the `mail_item`: a Done and the Trash ask, stamped with the same time. */
    fun fields(nowMs: Long): Map<String, FieldValue> =
        MailNeedsRules.doneFields(nowMs) + (MailItemFields.TRASH_ASKED_AT to nowMs.fv())

    /** True while [i]'s current Done is the Move to Trash tap (a later plain Done, after an Undo, archives as usual). */
    fun trashing(i: MailItem): Boolean {
        val at = i.trashAskedAtMs ?: return false
        return MailNeedsRules.done(i) && i.doneAskedAtMs == at && i.security == null
    }

    /**
     * The bar's line after the tap: one short line. Walk-through 2026-12-27 A11 (g01 10): the bar's own Undo button
     * says Undo, so the line doesn't say it again, and the email has left the list, so the sender needn't be named.
     */
    fun line(@Suppress("UNUSED_PARAMETER") from: String): String = LINE

    /** The bar's whole line: where the email went and for how long; Undo is said once, by the bar's button. */
    const val LINE = "Moved to Trash for 30 days"

    /** The bar's line never says Undo; its button does (A11, repeats). */
    const val UNDO_SAID_BY_BUTTON = true

    /** What a screen reader says for the answer. */
    fun spoken(from: String): String = "Move $from's email to Trash, kept there 30 days. The sender isn't blocked"
}
