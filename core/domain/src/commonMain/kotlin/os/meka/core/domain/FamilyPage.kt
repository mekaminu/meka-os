package os.meka.core.domain

/**
 * Family in the shared Life page shape (walk-through 2026-12-01, A18: Family had no ⓘ, no + Add and no tiles, the sharing
 * note sat on the page as a paragraph, and School emails was a bare heading over separate pill cards). Now, like every
 * page under Ask ([LifePageRules]):
 *
 * - the title with an ⓘ that says what is shared (and that nothing else leaves Navilife) and what the School emails
 *   switches do, so neither is a paragraph on the page;
 * - one gold **+ Add** whose sheet offers "A link for <partner>" (About you's partner) when one can be made, and
 *   otherwise one line saying why not (no partner yet, their link is already on, or this device isn't connected), so
 *   the page never shows a button that can't work;
 * - tiles once there is a link on: how many joined and how many wait to be opened ([tiles]); the School emails card's own
 *   rows say each switch's On or Off, so no tile counts them (week 9 A9);
 * - **Shared with**: one row per link (on first, then up to three turned off), each opening a sheet with Turn off;
 * - **School emails**: one card of the four switches ("Task on the day · On"), each opening its On · Off sheet.
 *
 * Nothing is said twice: no summary line repeats the rows (the tiles count them). Pure; both apps draw [page].
 */
object FamilyPageRules {
    const val TITLE = "Family"
    const val INFO = "Who you share the shopping list, the week's dinners and the emergency card (read only) with. " +
        "Nothing else of yours leaves Navilife. School emails: what Navilife makes for each school event it adds for " +
        "you; a change applies to the next ones."
    const val LINKS_KEY = "family:links"
    const val LINKS_TITLE = "Shared with"
    const val SCHOOL_KEY = "family:school"
    const val ADD_TITLE = "Add to Family"
    const val ADD_LINK = "add:link"
    const val TURN_OFF = "Turn off"
    const val SHARE_AGAIN = "Share the link again"
    const val GONE = "This link isn't on the list any more."
    const val NOT_SHARED = FamilyRules.NOT_SHARED

    /**
     * Found and fixing, week 9, A11 (g16 3): why the server couldn't be read ("Connect this device to your server first.")
     * is the Shared with card's own last line, under "Not shared yet" or the last links read, never a loose line between
     * + Add and the cards.
     */
    const val PROBLEM_IN_CARD = true

    private const val ROW = "link:"
    private const val LEAD = "lead:"

    /** The key of a link's row. */
    fun rowKey(id: String): String = ROW + id

    /** The key of a School emails switch's row. */
    fun leadKey(key: String): String = LEAD + key

    /** The School emails switch a row key names, or null for another row. */
    fun leadOf(rowKey: String): String? = rowKey.takeIf { it.startsWith(LEAD) }?.removePrefix(LEAD)

    /** The link a row key names, from [v]; null when it's gone or the key isn't a link's. */
    fun link(v: FamilyView?, rowKey: String): FamilyRow? {
        if (v == null || !rowKey.startsWith(ROW)) return null
        val id = rowKey.removePrefix(ROW)
        return v.rows.firstOrNull { it.id == id }
    }

    /** True when + Add's one choice can make a link now: a partner in About you, none on for them, and the server read. */
    fun canAdd(v: FamilyView?): Boolean = v != null && v.problem == null && v.canInvite && v.inviteName != null

    /**
     * Walk-through 2026-12-06 A11: not connected, + Add stayed the filled gold pill of every working page while nothing on
     * the page could make a link. + Add is gold only while its sheet can make one ([canAdd]); otherwise it is outlined
     * (still one tap, its sheet saying why), so the page shows no gold button that can't work.
     */
    fun quietAdd(v: FamilyView?): Boolean = !canAdd(v)

    /** + Add's choices: the partner's link while it can be made, else none (the sheet says why, [addNote]). */
    fun addChoices(v: FamilyView?): List<AddChoice> {
        if (!canAdd(v)) return emptyList()
        val name = v!!.inviteName!!
        return listOf(AddChoice(ADD_LINK, "A link for $name", "To the shopping list, the dinners and the emergency card. ${FamilyRules.NOTE}"))
    }

    /** Why + Add's sheet has no choice, in one line; null while it has one. */
    fun addNote(v: FamilyView?): String? = when {
        v == null -> "Checking…"
        v.problem != null -> v.problem
        v.inviteName == null -> "Add your partner in About you first; their link is made here."
        !v.canInvite -> "${v.inviteName}'s link is already on. Turn it off on their row to make a new one."
        else -> null
    }

    /**
     * What Shared with says with no links: always "Not shared yet" first (week 9 A2: one phrase, not four), then the one
     * step that shares it, worded as the view's summary words it.
     */
    fun linksEmpty(v: FamilyView?): String {
        // The problem line above says why (walk-through 2026-12-06 A11: "+ Add makes Morgan's link" sat beside "Connect
        // this device to your server first.", inviting a tap that couldn't work).
        if (v?.problem != null) return NOT_SHARED
        return when (val name = v?.inviteName) {
            null -> FamilyRules.NO_PARTNER
            else -> FamilyRules.invitePrompt(name)
        }
    }

    /** The Shared with card's last line: why the server couldn't be read, or null while it was ([PROBLEM_IN_CARD]). */
    fun problemLine(v: FamilyView?): String? = when {
        notConnected(v) -> NOT_CONNECTED_FOOT
        else -> v?.problem?.takeIf { PROBLEM_IN_CARD }
    }

    /**
     * Found and fixing, week 10, A3 (g18 4): not connected, + Add stayed on the page beside "Connect this device to your
     * server first." Now the page has no + Add until this device is connected ([showsAdd]); the Shared with card says
     * why in its last line ([NOT_CONNECTED_FOOT]) and the one button under it is "Connect this device" ([connectAction]).
     */
    const val NOT_CONNECTED_FOOT = "This device isn't connected to your server yet, so nothing can be shared"

    /** True while this device isn't connected to the server (the view's problem says so). */
    fun notConnected(v: FamilyView?): Boolean = v?.problem == FamilyRules.NOT_CONNECTED

    /** Whether the page shows + Add: not while this device isn't connected (nothing on it could work). */
    fun showsAdd(v: FamilyView?): Boolean = !notConnected(v)

    /** The one button under Shared with while not connected ("Connect this device"); null otherwise. */
    fun connectAction(v: FamilyView?): String? = if (notConnected(v)) DeviceJoinRules.CONNECT_DEVICE else null

    /** The line under School emails while school events are off altogether (it says why every switch is dimmed); else null. */
    fun schoolNote(lead: SchoolLeadView?): String? = lead?.line?.takeIf { it == SchoolLeadRules.OFF_LINE }

    /**
     * The page's numbers (found and fixing, week 8, A12: "None joined / None waiting" over a card already saying it isn't
     * shared read as broken). With no link on there are none, as Shared with says so itself; otherwise only what there is
     * to count ("1 waiting", never "None joined" beside it). Week 9 A9 (g16 14): no "4 of 4 / school steps on" tile, as
     * the School emails card right below says each of its switches' On or Off (and why they're dimmed when off).
     */
    @Suppress("UNUSED_PARAMETER")
    fun tiles(v: FamilyView?, lead: SchoolLeadView?): List<PageTile> {
        val rows = v?.rows.orEmpty()
        val joined = rows.count { it.state == FamilyState.JOINED }
        val waiting = rows.count { it.state == FamilyState.WAITING }
        return listOfNotNull(
            if (joined == 0) null else PageTile("$joined", "joined", false),
            if (waiting == 0) null else PageTile("$waiting", "waiting", true),
        )
    }

    /** One School emails switch as a card row: its name, what it makes (or why it can't be chosen), On or Off. */
    fun leadRow(r: SchoolLeadRow): PageRow = PageRow(
        key = leadKey(r.key),
        name = r.title,
        line = SchoolLeadChoiceRules.reason(r) ?: r.line.substringAfter(" · ", ""),
        whenText = leadValue(r),
        lit = false,
    )

    /**
     * Found and fixing week 9, A14 (g16 14): a School emails switch's value says it opens its choices, "On ›" like every
     * other choice row's ("Not said ›", "1 h ›"), not a bare grey "On" that read as a label. A reminder whose task is off
     * opens nothing, so its "Off" keeps no chevron (its line says why).
     */
    fun leadValue(r: SchoolLeadRow): String {
        val value = if (r.on) SchoolLeadChoiceRules.ON_LABEL else SchoolLeadChoiceRules.OFF_LABEL
        return if (r.enabled) "$value$OPENS" else value
    }

    /** What a School emails switch that opens its choices ends with. */
    const val OPENS = " ›"

    fun page(v: FamilyView?, lead: SchoolLeadView?): LifePageView {
        val links = v?.rows.orEmpty().map { PageRow(rowKey(it.id), it.title, it.line, "", false) }
        val cards = buildList {
            add(LifePageRules.card(LINKS_KEY, LINKS_TITLE, links, empty = linksEmpty(v)).copy(foot = problemLine(v)))
            if (lead != null) add(LifePageRules.settings(SCHOOL_KEY, lead.title, lead.rows.map(::leadRow)))
        }
        return LifePageView(TITLE, INFO, tiles(v, lead), cards, ADD_TITLE, addChoices(v))
    }
}
