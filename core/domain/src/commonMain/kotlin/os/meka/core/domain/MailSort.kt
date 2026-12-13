package os.meka.core.domain

/**
 * Inbox autopilot, slice 2a: sorting each email by rules, from its headers only (never a body). Non-AI, pure,
 * unit-tested; MEKA's server runs it over the headers it keeps (slice 1c) and the apps show the counts.
 *
 * The buckets are Meka's (2026-10-12): Needs you · FYI · Newsletter · Receipt/order · Notification · Promo · Junk.
 * Rules decide what headers make plain (Gmail's spam label and categories, List-Id/List-Unsubscribe, known shop and
 * carrier senders with order words, no-reply senders). Anything a person seems to have written lands in Needs you
 * with [MailSorted.sure] false: the safe side (nothing in Needs you is ever tidied away), and the AI looks at those in
 * slice 2b ([afterAi]: Needs you or FYI, from the sender and subject only). Mail from public bodies and schools (gov.uk, nhs, police, sch.uk) is always Needs you, sure.
 * Account-security mail from a provider's real domain ([MailSecurityRules]) is Needs you (a code: FYI), sure, and never tidied.
 * Sorting changes nothing in the mailbox; acting on it is slice 3.
 */
enum class MailSort(val one: String, val many: String) {
    NEEDS_YOU("needs you", "need you"),
    FYI("FYI", "FYI"),
    NEWSLETTER("newsletter", "newsletters"),
    RECEIPT("receipt or order", "receipts and orders"),
    NOTIFICATION("notification", "notifications"),
    PROMO("promo", "promos"),
    JUNK("junk", "junk");

    companion object {
        fun of(stored: String?): MailSort? = entries.firstOrNull { it.name == stored }
    }
}

/** Why a rule sorted it (the server stores [name]; slice 4's "why" line reads [line]). */
enum class MailSortReason(val line: String) {
    SPAM("In Gmail's spam"),
    PUBLIC_BODY("From a public body or school · always yours"),
    ORDER_WORDS("An order, receipt or delivery"),
    CARRIER("From a delivery company"),
    GMAIL_PROMOTIONS("Gmail filed it under Promotions"),
    PROMO_WORDS("A mailing list with sale words"),
    MAILING_LIST("A mailing list (it has an unsubscribe link)"),
    GMAIL_FORUMS("Gmail filed it under Forums"),
    GMAIL_SOCIAL("Gmail filed it under Social"),
    GMAIL_UPDATES("Gmail filed it under Updates"),
    NO_REPLY("Sent by a no-reply address"),
    /** Inbox fixes, slice 1: its own headers say it was sent in bulk (Precedence: bulk/list, Auto-Submitted). */
    BULK("Sent in bulk (its headers say so)"),
    PERSON("A person writing to you"),
    NO_SENDER("No sender to go by"),
    /** Slice 2b: MEKA's AI read the sender and subject of an unsure one. */
    AI_NEEDS_YOU("Navilife's AI read the sender and subject · it needs you"),
    AI_FYI("Navilife's AI read the sender and subject · just so you know"),
    /** The AI was asked but gave no clear answer: kept as Needs you (the safe side), not asked again. */
    AI_UNCLEAR("Navilife's AI couldn't tell · kept for you"),
    /** Inbox fixes, slice 4: from someone Meka has written to (his sent mail): his, never asked about, never tidied. */
    KNOWN_PERSON("Someone you've written to · always yours"),
    /** [MailSecurityRules]: an account-security email from the provider's real domain: never tidied. */
    SECURITY("About your account's security, from the provider's real address · always kept in your inbox"),
    /** [MailSecurityRules]: a sign-in or verification code from the provider's real domain: kept in the inbox. */
    SECURITY_CODE("A sign-in or verification code · kept in your inbox"),
    /** [MailScamRules]: names a company and threatens or promises something, but isn't from the company's domain. */
    SCAM("Possible scam · it names a company but isn't sent from the company's address"),
    /** [MailScamRules]: the same kind of warning from the company's real domain. */
    BRAND_NOTICE("From the company's real address · log in yourself, not through the email's link"),
    /** [MailScamRules.prize]: a prize draw, lottery or competition. */
    PRIZE("A prize draw or competition · marketing"),
    /** [MailScamRules.digest]: an account digest or activity summary. */
    DIGEST("An account digest or activity summary · nothing to answer"),
    /** [MailSortRules.mine]: sent from one of his own addresses. */
    OWN("From you · a note to yourself"),
    /**
     * The unread count went up (2026-10-18: six "Run failed: ci" emails unread): an automatic alert from a service's
     * own no-reply address (a build, a favourite, a mention), a notification even when it carries a mailing-list header.
     */
    SERVICE_ALERT("An automatic alert from a service you use · nothing to answer"),
    /**
     * School emails first, slice 1 (Meka 2026-11-24): from the children's school, its own domain or the messaging
     * service it sends through ([SchoolMailRules.isSchoolMail]): always Needs you, never tidied, never a newsletter.
     */
    SCHOOL("From the children's school · always yours, never tidied");

    companion object {
        fun of(stored: String?): MailSortReason? = entries.firstOrNull { it.name == stored }
    }
}

/** What the rules see of one email: headers only. */
data class MailSortFacts(
    val fromAddress: String?,
    val fromName: String?,
    val subject: String?,
    /** Gmail's label ids (INBOX, SPAM, CATEGORY_PROMOTIONS…); Outlook has none. */
    val labels: List<String>,
    val listUnsubscribe: String?,
    val listId: String?,
)

/** A sorted email. [sure] false: the rules leaned the safe way and the AI should look again (slice 2b). */
data class MailSorted(val sort: MailSort, val reason: MailSortReason, val sure: Boolean)

object MailSortRules {
    /** Domains whose mail is always Needs you, never tidied (with their subdomains). */
    val PUBLIC_SUFFIXES = listOf("gov.uk", "nhs.uk", "nhs.net", "police.uk", "sch.uk", "parliament.uk")

    /** Carriers: anything from them is about a parcel. */
    val CARRIERS = listOf("royalmail.com", "dpd.co.uk", "dpdlocal.co.uk", "evri.com", "myhermes.co.uk", "ups.com", "dhl.com",
        "dhl.co.uk", "parcelforce.com", "yodel.co.uk", "inpost.co.uk", "fedex.com")

    /** Words in a subject that mean an order, a receipt or a delivery (lower case). */
    val ORDER_WORDS = listOf(
        "receipt", "your order", "order confirm", "order #", "order no", "order number", "invoice", "payment received",
        "payment confirmation", "thanks for your payment", "thank you for your payment", "refund", "booking confirm",
        "your booking", "dispatched", "has shipped", "have shipped", "been shipped", "out for delivery", "delivered",
        "your delivery", "your parcel", "tracking number", "e-ticket", "your tickets",
    )

    /** Words in a mailing list's subject that mean selling (lower case). */
    val PROMO_WORDS = listOf(
        "% off", "sale", "deal", "offer", "discount", "voucher", "promo code", "free delivery", "free shipping",
        "black friday", "cyber monday", "limited time", "last chance", "ends tonight", "ends soon", "save £", "save up to",
        "new arrivals", "shop now", "don't miss",
    )

    /** The part before @ of senders no one reads replies to. */
    val NO_REPLY = listOf("noreply", "no-reply", "no_reply", "donotreply", "do-not-reply", "do_not_reply", "notifications",
        "notification", "notify", "alerts", "alert", "mailer-daemon", "postmaster", "automated", "auto-confirm", "bounce")

    /**
     * Inbox fixes, slice 1: the label the server adds to an email whose own headers say it was sent in bulk ([bulk]), so
     * the rules (which see labels) can tell. Never written to the mailbox.
     */
    const val BULK_LABEL = "NAVILIFE_BULK"

    /**
     * True when an email's `Precedence` is bulk, list or junk, or its `Auto-Submitted` is anything but "no" (RFC 3834:
     * a machine sent it). Header values are untrusted text: only these words count.
     */
    fun bulk(precedence: String?, autoSubmitted: String?): Boolean {
        val p = precedence?.trim()?.lowercase()
        val a = autoSubmitted?.trim()?.lowercase()?.substringBefore(';')?.trim()
        return p == "bulk" || p == "list" || p == "junk" || (!a.isNullOrEmpty() && a != "no")
    }

    /**
     * Inbox fixes, slice 1: Outlook's change feed carries no list headers, so an email the rules could only call a
     * person's (unsure) has its own headers read once ([bulk], List-Unsubscribe, List-Id) before it counts as "needs you".
     */
    fun wantsHeaderLook(f: MailSortFacts, inInbox: Boolean): Boolean = inInbox && wantsAi(sort(f))

    fun domain(address: String?): String? = address?.substringAfterLast('@', "")?.trim()?.trimEnd('>')?.lowercase()?.ifEmpty { null }

    private fun endsWithDomain(domain: String, suffix: String) = domain == suffix || domain.endsWith(".$suffix")

    private fun local(address: String?): String = address?.substringBefore('@')?.trim()?.trimStart('<')?.lowercase().orEmpty()

    /**
     * Services whose no-reply mail is an automatic alert (CI runs, item favourites, mentions), sorted Notification
     * rather than Newsletter even with a List-Id header: tidied and marked read like any notification.
     */
    val SERVICE_ALERT_DOMAINS = listOf(
        "github.com", "gitlab.com", "bitbucket.org", "atlassian.net", "discord.com", "slack.com", "linear.app",
        "vinted.co.uk", "vinted.com",
    )

    /** True for a no-reply style sender ("no-reply@", "notifications@", "noreply.alerts@"…). */
    fun isAutomated(address: String?): Boolean {
        val l = local(address)
        if (l.isEmpty()) return false
        return NO_REPLY.any { l == it || l.startsWith("$it.") || l.startsWith("$it-") || l.startsWith("${it}_") || l.startsWith("$it+") || l.endsWith(".$it") || l.endsWith("-$it") }
    }

    private fun hasWord(text: String, words: List<String>): Boolean = words.any { w ->
        var i = text.indexOf(w)
        while (i >= 0) {
            // Whole words only for short words ("sale" not "wholesale", "deal" not "dealer"): letters must not touch.
            val before = i == 0 || !text[i - 1].isLetter()
            val after = i + w.length >= text.length || !text[i + w.length].isLetter() || !w.last().isLetter()
            if (before && after) return@any true
            i = text.indexOf(w, i + 1)
        }
        false
    }

    fun sort(f: MailSortFacts): MailSorted {
        val labels = f.labels.toSet()
        val domain = domain(f.fromAddress)
        val subject = f.subject?.lowercase().orEmpty()
        val list = !f.listId.isNullOrBlank() || !f.listUnsubscribe.isNullOrBlank()
        val scam = MailScamRules.check(f.fromAddress, f.fromName, f.subject)
        fun sure(s: MailSort, r: MailSortReason) = MailSorted(s, r, true)
        return when {
            "SPAM" in labels -> sure(MailSort.JUNK, MailSortReason.SPAM)
            // Account-security mail from the provider's real domain: kept, whatever its other headers say.
            MailSecurityRules.sorted(f.fromAddress, f.subject) != null -> MailSecurityRules.sorted(f.fromAddress, f.subject)!!
            // School emails first: a school's own domain or the messaging service it sends through, even as a list.
            SchoolMailRules.serviceSender(f.fromAddress) && scam?.kind != MailScamKind.SCAM -> sure(MailSort.NEEDS_YOU, MailSortReason.SCHOOL)
            domain != null && PUBLIC_SUFFIXES.any { endsWithDomain(domain, it) } -> sure(MailSort.NEEDS_YOU, MailSortReason.PUBLIC_BODY)
            // A company named with a threat or a promise from a domain that isn't the company's: a possible scam, kept.
            scam?.kind == MailScamKind.SCAM -> sure(MailSort.NEEDS_YOU, MailSortReason.SCAM)
            // The same from the company's real domain (not its marketing): kept, with "log in yourself".
            scam?.kind == MailScamKind.REAL && !list && "CATEGORY_PROMOTIONS" !in labels -> sure(MailSort.NEEDS_YOU, MailSortReason.BRAND_NOTICE)
            domain != null && CARRIERS.any { endsWithDomain(domain, it) } -> sure(MailSort.RECEIPT, MailSortReason.CARRIER)
            hasWord(subject, ORDER_WORDS) && (list || isAutomated(f.fromAddress) || "CATEGORY_UPDATES" in labels || "CATEGORY_PURCHASES" in labels) ->
                sure(MailSort.RECEIPT, MailSortReason.ORDER_WORDS)
            "CATEGORY_PROMOTIONS" in labels -> sure(MailSort.PROMO, MailSortReason.GMAIL_PROMOTIONS)
            list && hasWord(subject, PROMO_WORDS) -> sure(MailSort.PROMO, MailSortReason.PROMO_WORDS)
            MailScamRules.prize(f.subject) -> sure(MailSort.PROMO, MailSortReason.PRIZE)
            domain != null && SERVICE_ALERT_DOMAINS.any { endsWithDomain(domain, it) } && isAutomated(f.fromAddress) ->
                sure(MailSort.NOTIFICATION, MailSortReason.SERVICE_ALERT)
            "CATEGORY_FORUMS" in labels -> sure(MailSort.NEWSLETTER, MailSortReason.GMAIL_FORUMS)
            "CATEGORY_SOCIAL" in labels -> sure(MailSort.NOTIFICATION, MailSortReason.GMAIL_SOCIAL)
            list -> sure(MailSort.NEWSLETTER, MailSortReason.MAILING_LIST)
            BULK_LABEL in labels -> sure(MailSort.NOTIFICATION, MailSortReason.BULK)
            "CATEGORY_UPDATES" in labels -> sure(MailSort.NOTIFICATION, MailSortReason.GMAIL_UPDATES)
            isAutomated(f.fromAddress) -> sure(MailSort.NOTIFICATION, MailSortReason.NO_REPLY)
            MailScamRules.digest(f.subject) -> sure(MailSort.NOTIFICATION, MailSortReason.DIGEST)
            domain == null -> MailSorted(MailSort.NEEDS_YOU, MailSortReason.NO_SENDER, false)
            else -> MailSorted(MailSort.NEEDS_YOU, MailSortReason.PERSON, false)
        }
    }

    /**
     * The account's line in Mail: "In the inbox · 6 need you · 30 newsletters · 12 receipts and orders …" in
     * [MailSort] order, zeros left out; "Inbox clear" when nothing is there; null before the server has sorted
     * anything (an older server, or headers still being read).
     */
    fun summary(counts: Map<String, Int>?): String? = summary(counts, 0)

    /**
     * Found and fixing week 8, A4 (g7a 1): the server sorts a possible scam as Needs you (it reads like a person), but
     * Needs you, the ten-minute inbox and Mail's Life audit keep it out of mail to answer ([MailScamListRules]), so
     * Personal said "7 need you" over the audit's "6 emails waiting on you". [scams] (this account's possible scams
     * still showing) come out of Needs you's number and are said on their own: "In the inbox · 6 need you · 1 possible
     * scam · …".
     */
    fun summary(counts: Map<String, Int>?, scams: Int): String? {
        if (counts == null) return null
        val held = scams.coerceIn(0, counts[MailSort.NEEDS_YOU.name] ?: 0)
        val parts = MailSort.entries.flatMap { s ->
            val n = (counts[s.name] ?: 0) - if (s == MailSort.NEEDS_YOU) held else 0
            listOfNotNull(
                n.takeIf { it > 0 }?.let { "$it ${if (it == 1) s.one else s.many}" },
                if (s == MailSort.NEEDS_YOU && held > 0) MailScamListRules.short(held) else null,
            )
        }
        return if (parts.isEmpty()) INBOX_CLEAR else "In the inbox · " + parts.joinToString(" · ")
    }

    /** The AI's two answers (slice 2b). It only ever chooses between these: nothing it says can make mail Junk or Promo. */
    const val AI_NEEDS_YOU = "needs_you"
    const val AI_FYI = "fyi"

    /**
     * Slice 2b: what an unsure email becomes after the AI looked. Only an unsure Needs you is ever asked, and the
     * answer can only keep it Needs you or make it FYI; anything else (no answer, an unknown word) keeps it Needs you.
     * Every result is sure, so the same email is never asked about twice (until its headers change).
     */
    fun afterAi(lane: String?): MailSorted = when (lane?.trim()?.lowercase()) {
        AI_FYI -> MailSorted(MailSort.FYI, MailSortReason.AI_FYI, true)
        AI_NEEDS_YOU -> MailSorted(MailSort.NEEDS_YOU, MailSortReason.AI_NEEDS_YOU, true)
        else -> MailSorted(MailSort.NEEDS_YOU, MailSortReason.AI_UNCLEAR, true)
    }

    /**
     * Inbox fixes, slice 4: the people Meka has written to, from his sent mail's To and Cc (lower case): never his own
     * addresses, never a no-reply style address (a reply to a form or a ticket isn't a person he knows). Addresses are
     * untrusted text: anything without one @ and a dot after it is left out.
     */
    fun correspondents(recipients: Iterable<String?>, own: Set<String>): Set<String> = recipients.mapNotNull { r ->
        val a = r?.trim()?.trimStart('<')?.trimEnd('>')?.lowercase() ?: return@mapNotNull null
        val at = a.indexOf('@')
        if (at <= 0 || at != a.lastIndexOf('@') || '.' !in a.substring(at + 1) || a.any { it.isWhitespace() }) return@mapNotNull null
        a.takeIf { it !in own && !isAutomated(it) }
    }.toSet()

    /**
     * Inbox fixes, slice 4: an email the rules left unsure (a person seems to have written it) from someone he has
     * written to is his for sure: Needs you, not asked about (the AI's look is saved for strangers). Anything the rules
     * were sure of (a mailing list, a no-reply) and anything the AI already answered is left as it is.
     */
    fun known(s: MailSorted, fromAddress: String?, correspondents: Set<String>): MailSorted {
        val a = fromAddress?.trim()?.trimStart('<')?.trimEnd('>')?.lowercase() ?: return s
        // A prize or digest subject from someone he writes to is still a person writing (the junk fix's word rules).
        val words = s.reason == MailSortReason.PRIZE || s.reason == MailSortReason.DIGEST
        return if ((wantsAi(s) || words) && a in correspondents) MailSorted(MailSort.NEEDS_YOU, MailSortReason.KNOWN_PERSON, true) else s
    }

    /**
     * Inbox junk fix (Meka, 2026-10-17): an email from one of his own addresses ([own], lower case) is a note to
     * himself: FYI, sure, never "needs you". Spam and account-security sorts are left as they are.
     */
    fun mine(s: MailSorted, fromAddress: String?, own: Set<String>): MailSorted {
        val a = fromAddress?.trim()?.trimStart('<')?.trimEnd('>')?.lowercase() ?: return s
        if (a !in own || s.reason == MailSortReason.SPAM || MailSecurityRules.kept(s.reason)) return s
        return MailSorted(MailSort.FYI, MailSortReason.OWN, true)
    }

    /**
     * School emails first, slice 1: an email [school] says is the school's ([SchoolMailRules.isSchoolMail], with his
     * household's About you) is Needs you, sure, as [MailSortReason.SCHOOL]; Gmail's spam, account-security mail and a
     * possible scam keep their sort.
     */
    fun school(s: MailSorted, school: Boolean): MailSorted {
        if (!school || s.reason == MailSortReason.SCHOOL || s.reason == MailSortReason.SPAM || s.reason == MailSortReason.SCAM ||
            MailSecurityRules.kept(s.reason)) return s
        return MailSorted(MailSort.NEEDS_YOU, MailSortReason.SCHOOL, true)
    }

    /** True for a sort the AI should look at: the rules leaned the safe way (a person, or no sender). */
    fun wantsAi(s: MailSorted): Boolean = !s.sure && s.sort == MailSort.NEEDS_YOU

    const val INBOX_CLEAR = "Inbox clear · nothing from the last 60 days waiting"
}
