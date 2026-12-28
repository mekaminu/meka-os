package os.meka.android.screens

import os.meka.core.domain.CaptureApp
import os.meka.core.domain.NeedsYouLayoutRules
import os.meka.core.domain.People
import os.meka.core.domain.TriageCard
import os.meka.core.domain.TriageChat
import os.meka.core.domain.TriageChatRules
import os.meka.core.domain.TriageLane

/**
 * Found and fixing week 9, A6 (g01 8): the one day of chats every Needs you Messages shot shares. The groups shot read
 * "Lee · 14:40" with every badge "1 to reply" while the Look shot beside it read "Morgan · 19:23" with a "2 to reply"
 * group, two different days for one page. Both now draw these, as the app's own rows (TriageChatRules.chats): three chats
 * to reply to (his wife, the game testing group's two asks, Lee), newest first, 4 to reply, and seven FYI chats (Casey
 * and Robin newest, five earlier in the day), the groups shot's FYI rows and the Look shot's alike. Every one came in
 * during the working day, before the groups shot's "At work until 17:30". Invented names only (rule 13).
 */
object ShotMessages {
    data class Line(val id: String, val who: String, val hhmm: String, val gist: String, val reply: Boolean, val group: String? = null)

    const val GROUP = "Game testing group"

    val lines = listOf(
        Line("a1", ShotLife.PARTNER, "12:08", "All is well, homework and activities done", reply = false),
        Line("a2", ShotLife.PARTNER, "12:10", "Can you send the times for Saturday?", reply = true),
        Line("g1", "Jo", "13:25", "Who's bringing the controllers on Friday?", reply = true, group = GROUP),
        Line("g2", "Kim", "13:26", "Says she isn't in the group and asks you to add her", reply = true, group = GROUP),
        Line("m1", "Lee", "14:40", "Are we still on for lunch tomorrow?", reply = true),
        Line("f1", "Robin", "15:02", "Booked the table for Friday", reply = false),
        Line("f2", "Casey", "15:10", "Loved your message", reply = false),
        // Found and fixing week 10, A8 (g01 7, g02 5): the groups shot's seven FYI chats are this day's too (it drew a
        // seven of its own, Lee and Priya among them, beside the Look shot's two), so every shot says "7 FYI".
        Line("f3", "Morgan", "13:50", "Shared the parking details", reply = false),
        Line("f4", "Kim", "11:40", "Sent the photos from the party", reply = false),
        Line("f5", "Jo", "11:05", "Shared the quiz answers", reply = false),
        Line("f6", "Chris Taylor", "10:30", "Says thanks for Saturday", reply = false),
        Line("f7", "Jordan", "09:12", "Is running ten minutes late", reply = false),
    )

    /** The newest chat to reply to, which the Look shot opens: its message shows once, under it. */
    const val NEWEST_REPLY = "Are we still on for lunch tomorrow?"

    fun card(l: Line): TriageCard {
        val from = if (l.group != null) "${l.who} in ${l.group} · ${l.hhmm}" else "${l.who} · ${l.hhmm}"
        val (h, m) = l.hhmm.split(":").map { it.toLong() }
        return TriageCard(l.id, if (l.reply) TriageLane.NEEDS_REPLY else TriageLane.FYI, People.key(ShotLife.sender(l.group ?: l.who)),
            from, l.gist, null, CaptureApp.WHATSAPP, l.group != null, (h * 60 + m) * 60_000L, "spoken", l.group)
    }

    val chats: List<TriageChat> get() = TriageChatRules.chats(lines.map(::card))

    /** The FYI chats as the FYI rows draw them, newest first (Casey, Robin, Morgan, …). */
    val fyiRows: List<os.meka.core.domain.NeedsYouFyiRow> get() = NeedsYouLayoutRules.fyi(chats).map(NeedsYouLayoutRules::fyiRow)

    /** The chats to reply to, as the Messages box and the Look shot's cards draw them. */
    val toReply: List<TriageChat> get() = NeedsYouLayoutRules.messages(chats)

    /** The header's "4 to reply" and the Reply chip: the badges' sum. */
    val replies: Int get() = NeedsYouLayoutRules.replyCount(chats)
}
