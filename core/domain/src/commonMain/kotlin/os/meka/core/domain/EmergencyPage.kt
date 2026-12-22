package os.meka.core.domain

/**
 * Ask → Emergency card in the page shape (every page under Ask in one shape, slice 12; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ (what the card is for, who sees it, and that secrets are
 * turned away), one gold + Add (Someone to call · Where something is · A key account, each a field in the sheet: "GP:
 * Dr Patel, 01632 123456"), three numbers (people to call, things noted, key accounts), then one card a part — **Who
 * to call**, **Where things are**, **Key accounts** — each at most five rows with See all. A line's row opens its
 * sheet with its details, a field to change them and Remove. Built from the [EmergencyView] both apps already have;
 * nothing new is read or sent, and the same refusals apply (no passwords, PINs or numbers). Non-AI, pure.
 */
object EmergencyPageRules {
    const val TITLE = "Emergency card"
    /** Everything the page used to say at its foot too (week 8, A15: help sits behind the ⓘ, [EmergencyGold]). */
    const val INFO = "One page your partner can open from their family page in a hurry: who to call, where important things are, and key accounts by name. " +
        "They can read it but can't change it. Passwords, PINs and card or account numbers are turned away; write where they're kept instead."
    const val ADD_TITLE = "Add to the emergency card"
    const val GONE = "That line isn't on the card now"
    /** A line with only a name. */
    const val NAME_ONLY = "Name only"
    /** The row sheet's field: short enough for one line on the cover screen (its number broke over two). */
    /**
     * Walk-through 2026-12-20 A2 (g20 1): the line's sheet showed its details as text over an empty field whose example
     * was a phone number whatever the line ("e.g. 01632 123456" under Wills), and only the keyboard's Done saved it.
     * Now the field holds the details themselves ([fieldValue]; empty under a name-only line), its hint names the line
     * ([changeHint]), and a Save ([SAVE]) shows while what's typed differs from what's kept ([canSave]).
     */
    fun changeHint(row: EmergencyRow): String = "New details for ${row.title}"

    /** What the line's sheet field starts with: its details as kept, empty when only a name was typed. */
    fun fieldValue(row: EmergencyRow): String = row.detail?.trim().orEmpty()

    /** Whether the sheet's Save shows: something typed, and not the details as they already are. */
    fun canSave(row: EmergencyRow, typed: String): Boolean = typed.trim().let { it.isNotEmpty() && it != fieldValue(row) }

    const val SAVE = "Save"

    /** + Add's three choices, one a part; the key is the part's [EmergencySection.key]. */
    val ADD_CHOICES = listOf(
        AddChoice(EmergencySection.CALL.key, "Someone to call", "A name, a colon, then the details, e.g. ${EmergencySection.CALL.hint}"),
        AddChoice(EmergencySection.DOCUMENTS.key, "Where something is", "What, a colon, then where, e.g. ${EmergencySection.DOCUMENTS.hint}"),
        AddChoice(EmergencySection.ACCOUNTS.key, "A key account", "By name only, never its number, e.g. ${EmergencySection.ACCOUNTS.hint}"),
    )

    /** The field's hint for a choice: the part's one-line example. */
    fun hint(choice: String): String = EmergencySection.of(choice)?.hint ?: EmergencySection.CALL.hint

    /** What TalkBack and VoiceOver read for the field. */
    fun spokenHint(choice: String): String = EmergencySection.of(choice)?.spokenHint ?: EmergencySection.CALL.spokenHint

    fun lineKey(id: String): String = "line:$id"

    /**
     * Walk-through 2026-12-01 A17: a blank card said how to start four times (the summary "Empty. Add who to call…",
     * three "None … yet" tiles and three cards each naming "+ Add"), unlike its sibling pages. Now, like Facts and
     * Errands, it says it once in one raised card with [ADD_FIRST] under it, and no tiles or cards follow
     * until a line is added. The ⓘ still says who sees the card and what is turned away.
     *
     * Walk-through 2026-12-20 A8 (g20 10): the line then asked for three things ("Add who to call, where important
     * things are and key accounts") over one button that adds only the first. Now it asks for that one first, its
     * example a person to call, and says the other two follow, so the line and [ADD_FIRST] say the same thing.
     */
    const val EMPTY_LINE = "Nothing here yet. Start with who to call, for example GP: Dr Patel, 01632 123456. Where important things are and key accounts by name can follow."

    /** The part of [EMPTY_LINE] that asks for something now: the one thing [ADD_FIRST] adds. */
    const val EMPTY_ASK = "Start with who to call"

    /** The blank card's one button under [EMPTY_LINE]; it opens + Add on Someone to call. */
    const val ADD_FIRST = "Add someone to call"

    /** The + Add choice [ADD_FIRST] opens on. */
    val ADD_FIRST_CHOICE: String get() = EmergencySection.CALL.key

    /** Whether the card is blank: no lines at all, so only the one line and button show. */
    fun blank(view: EmergencyView): Boolean = view.groups.all { it.rows.isEmpty() }

    /** Whether the three numbers show: not on a blank card. */
    fun showsTiles(view: EmergencyView): Boolean = !blank(view)

    /** The line under the header: [EMPTY_LINE] on a blank card, else the view's summary. */
    fun summary(view: EmergencyView): String = if (blank(view)) EMPTY_LINE else view.summary

    /**
     * Week 7 A15: no "7 lines" over the three counts ([LifePageRules.headerLine]); the read-only card his partner sees
     * keeps its [EmergencyRules.SHARED_SUMMARY], which counts nothing.
     */
    fun headerLine(view: EmergencyView): String? =
        if (view.summary == EmergencyRules.SHARED_SUMMARY) view.summary else LifePageRules.headerLine(summary(view), showsTiles(view), blank(view))

    /**
     * An empty part's card line on a card that has lines. Walk-through 2026-12-20 A8 (g20 3): with only a GP, each empty
     * part was said three ways: its tile ("Nothing / placed yet"), its card's title and the card's "Nothing yet. Tap +
     * Add…". The tile already says the part is empty, so the card says only how to fill it, with the part's example.
     */
    internal fun empty(section: EmergencySection): String = when (section) {
        EmergencySection.CALL -> "Tap + Add and pick “Someone to call”, e.g. ${EmergencySection.CALL.hint}."
        EmergencySection.DOCUMENTS -> "Tap + Add and pick “Where something is”, e.g. ${EmergencySection.DOCUMENTS.hint}."
        EmergencySection.ACCOUNTS -> "Tap + Add and pick “A key account”, by name only, e.g. ${EmergencySection.ACCOUNTS.hint}."
    }

    /** The openers an empty part's card line no longer starts with: its tile says them ([empty]). */
    val EMPTY_SAID_BY_TILE = listOf("No one yet", "Nothing yet", "None yet")

    /**
     * Under Who to call, details longer than this lead with the phone number, so the number is what the cover screen
     * shows before the app's own one-line cut (A14, walk-through 2026-11-15).
     */
    const val SHORT_LINE = 34

    /**
     * A row's grey line: the whole details (spaces tidied), cut by the row's width on screen, never by a count of
     * characters, so the open Fold and the Mac show as much as they have room for (A14: "the grey box file in the
     * loft…" was cut with ~1,400 px spare). Under Who to call, long details lead with the phone number as typed ("07700
     * 900123 · Pat two doors down with the spare key"), so the cover screen always shows the number. [NAME_ONLY] for a
     * name alone. The sheet has the details as typed.
     */
    fun shortLine(r: EmergencyRow): String {
        val d = r.detail?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() } ?: return NAME_ONLY
        if (d.length <= SHORT_LINE || r.phone == null) return PhraseGlue.kept(d)
        val phone = EmergencyRules.digitRuns(d).firstOrNull(EmergencyRules::isPhone)?.trim() ?: return PhraseGlue.kept(d)
        val rest = listOf(d.substringBefore(phone), d.substringAfter(phone))
            .map { it.trim().trim(',', ';', '.', ' ') }.filter { it.isNotEmpty() }.joinToString(", ")
        return PhraseGlue.kept(if (rest.isEmpty()) phone else "$phone · $rest")
    }

    private fun pageRow(r: EmergencyRow): PageRow = PageRow(lineKey(r.id), r.title, shortLine(r), "", false)

    private fun group(view: EmergencyView, cardKey: String): EmergencyGroup? = view.groups.firstOrNull { it.section == cardKey }

    /** Every row of the card [cardKey] (See all), not only the first five. */
    fun allRows(view: EmergencyView, cardKey: String): List<PageRow> = group(view, cardKey)?.rows?.map(::pageRow).orEmpty()

    private fun count(view: EmergencyView, s: EmergencySection): Int = group(view, s.key)?.rows?.size ?: 0

    /**
     * A count, or with nothing to count a tile that reads as one sentence (week 9, A8: "None / accounts yet" and
     * "None / placed yet" had no subject): "No one / to call yet", "Nothing / placed yet", "No / key accounts yet".
     */
    private fun tile(n: Int, one: String, many: String, none: PageTile): PageTile =
        if (n == 0) none else PageTile("$n", if (n == 1) one else many, false)

    fun page(view: EmergencyView): LifePageView {
        if (blank(view)) return LifePageView(TITLE, INFO, emptyList(), emptyList(), ADD_TITLE, ADD_CHOICES)
        val tiles = listOf(
            tile(count(view, EmergencySection.CALL), "to call", "to call", PageTile("No one", "to call yet", false)),
            tile(count(view, EmergencySection.DOCUMENTS), "thing placed", "things placed", PageTile("Nothing", "placed yet", false)),
            tile(count(view, EmergencySection.ACCOUNTS), "key account", "key accounts", LifePageRules.none("key accounts yet")),
        )
        // Week 9, A9 (g20 4): each part's tile counts its card's lines, so the cards carry no pill saying it again.
        val cards = EmergencySection.entries.map { s ->
            LifePageRules.card(s.key, s.label, allRows(view, s.key), empty = empty(s), tileCounts = true)
        }
        return LifePageView(TITLE, INFO, tiles, cards, ADD_TITLE, ADD_CHOICES)
    }

    /** The line behind a row's key, as it is now; null once it has been removed. */
    fun line(view: EmergencyView, key: String): EmergencyRow? =
        key.takeIf { it.startsWith("line:") }?.removePrefix("line:")?.let { id ->
            view.groups.asSequence().flatMap { it.rows }.firstOrNull { it.id == id }
        }

    /** The part's name for a line's sheet ("Who to call"). */
    fun partLabel(row: EmergencyRow): String = EmergencySection.of(row.section)?.label ?: TITLE

    /**
     * What the row sheet's field adds: the line's own name with the newly typed details, so [EmergencyRules.addPlan]
     * updates that line (and turns away a secret or a number exactly as + Add does). Null when nothing was typed.
     */
    fun changeText(row: EmergencyRow, typed: String): String? = typed.trim().takeIf { canSave(row, it) }?.let { "${row.title}: $it" }
}
