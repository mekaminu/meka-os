package os.meka.core.domain

/**
 * Appearance's choices as rows opening sheets (walk-through week 5, A17: no open chip rows on a page; g5a 10:
 * "Appearance (Dark/Light/Auto, Expressive/Subtle/Off, Folded/Hidden/Shown, Calm/Always moving/Off)" stayed open on the
 * page). Each is now one card row saying what's chosen ("Theme" · "Dark" ›) opening a sheet of the same choices, the
 * chosen one lit, each saying what it does. A choice saves as the chip did and closes the sheet.
 *
 * The theme is per device and each app keeps its own store; here it is named by id ("dark", "light", "system": the
 * Mac's raw values, the Fold's ThemeChoice names lower-cased). Reuses Notifications' row and sheet shapes
 * ([NotifyChoiceRow], [NotifyChoice], [NotifyChoiceSheet]). Pure; nothing stored.
 */
object AppearanceChoiceRules {
    const val THEME_HEAD = "Theme"
    const val MOTION_HEAD = "Motion"
    const val TICKER_HEAD = "News ticker"

    const val DARK = "dark"
    const val LIGHT = "light"
    const val SYSTEM = "system"

    const val THEME_NOTE = "On this device only. Every colour blends across as it changes."
    const val MOTION_NOTE = "On this device only. The line under the row says what plays."
    const val DONE_NOTE = "The same on the Fold and the Mac."
    const val TICKER_NOTE = "On this device only. Topics picks what it carries."

    private data class Theme(val id: String, val label: String, val line: String)

    private val THEMES = listOf(
        Theme(DARK, "Dark", "Navilife's own look · calm in a dark room"),
        Theme(LIGHT, "Light", "Light pages for a bright room"),
        Theme(SYSTEM, "Auto", "Follows this device's own light or dark setting"),
    )

    private fun spoken(label: String, line: String, lit: Boolean) = "$label, $line" + if (lit) ", chosen" else ""

    private fun row(head: String, value: String) = NotifyChoiceRow(head, value, "$head, $value. Opens the choices")

    /**
     * Found and fixing week 10, A3 (g20 2): opened, Appearance's own line read "Dark · Dark, Light or Auto" right above
     * its Theme row's "Theme · Dark ›", so the theme showed twice. Opened, the line now names what the rows below hold
     * and no value; closed, it says what's in force, the theme and the motion ("Dark · Expressive motion"), since the rows
     * that say so are hidden.
     */
    const val OPEN_LINE = "Theme, motion, done tasks, news ticker"

    fun headLine(themeId: String?, motion: MotionChoice?, open: Boolean): String =
        if (open) OPEN_LINE else MotionRules.lit(motion).let { m ->
            "${themeLabel(themeId)} · " + if (m == MotionChoice.OFF) "motion off" else "${m.label} motion"
        }

    // ---- Theme ----

    /** The theme in force: an unknown or missing id is Dark, the default. */
    fun themeId(id: String?): String = THEMES.firstOrNull { it.id == id?.lowercase() }?.id ?: DARK

    fun themeLabel(id: String?): String = THEMES.first { it.id == themeId(id) }.label

    fun themeRow(id: String?): NotifyChoiceRow = row(THEME_HEAD, themeLabel(id))

    fun themeSheet(id: String?): NotifyChoiceSheet {
        val now = themeId(id)
        return NotifyChoiceSheet(THEME_HEAD, THEME_NOTE, THEMES.map { t ->
            NotifyChoice(t.id, t.label, t.line, t.id == now, spoken(t.label, t.line, t.id == now))
        })
    }

    /** The theme id a choice sets; null when the name isn't a choice or is already in force. */
    fun themeNamed(id: String?, name: String): String? =
        THEMES.firstOrNull { it.id == name }?.id?.takeIf { it != themeId(id) }

    // ---- Motion ----

    /** Nothing chosen reads as Expressive: it is what plays (Meka, 2026-10-08). */
    fun motionRow(stored: MotionChoice?): NotifyChoiceRow = row(MOTION_HEAD, MotionRules.lit(stored).label)

    fun motionSheet(stored: MotionChoice?): NotifyChoiceSheet {
        val lit = MotionRules.lit(stored)
        return NotifyChoiceSheet(MOTION_HEAD, MOTION_NOTE, MotionChoice.entries.map { m ->
            NotifyChoice(m.id, m.label, m.line, m == lit, spoken(m.label, m.line, m == lit))
        })
    }

    /**
     * The motion a choice sets; null when the name isn't a choice or is already what's stored. Expressive with nothing
     * chosen is still stored when picked, so the choice is his, not the default.
     */
    fun motionNamed(stored: MotionChoice?, name: String): MotionChoice? =
        MotionRules.choice(name)?.takeIf { it != stored }

    // ---- Done tasks on Today ----

    fun doneRow(show: DoneShow): NotifyChoiceRow = row(DoneTodayRules.HEADING, show.label)

    fun doneSheet(show: DoneShow): NotifyChoiceSheet = NotifyChoiceSheet(DoneTodayRules.HEADING, DONE_NOTE, DoneShow.entries.map { s ->
        NotifyChoice(s.code, s.label, s.line, s == show, spoken(s.label, s.line, s == show))
    })

    fun doneNamed(show: DoneShow, name: String): DoneShow? =
        DoneShow.entries.firstOrNull { it.code == name }?.takeIf { it != show }

    // ---- News ticker ----

    fun tickerRow(mode: TickerMode): NotifyChoiceRow = row(TICKER_HEAD, mode.label)

    fun tickerSheet(mode: TickerMode): NotifyChoiceSheet = NotifyChoiceSheet(TICKER_HEAD, TICKER_NOTE, TickerMode.entries.map { m ->
        NotifyChoice(m.id, m.label, m.line, m == mode, spoken(m.label, m.line, m == mode))
    })

    fun tickerNamed(mode: TickerMode, name: String): TickerMode? =
        TickerMode.entries.firstOrNull { it.id == name }?.takeIf { it != mode }

    // ---- About this device (walk-through week 8, A5) ----

    /**
     * Walk-through week 8, A5 (g10 1): Settings' Appearance card showed developer output among his choices — the fold's
     * hinge line, the tagline, "Navilife 0.1.1 · build 1" and the Motion check's table. They now sit folded under one
     * last row, "About this phone" (the Mac: "About this Mac"), closed until he opens it. The Motion check's result
     * stays on the card only when it is something to do (animations off: tap to turn them on).
     */
    const val ABOUT_PHONE = "About this phone"
    const val ABOUT_MAC = "About this Mac"
    const val ABOUT_PHONE_LINE = "Version · motion check · how it's held"
    const val ABOUT_MAC_LINE = "Version · motion check"

    fun aboutHead(mac: Boolean): String = if (mac) ABOUT_MAC else ABOUT_PHONE

    fun aboutLine(mac: Boolean): String = if (mac) ABOUT_MAC_LINE else ABOUT_PHONE_LINE

    /** The row's spoken state: "About this phone, Version · motion check · how it's held, collapsed". */
    fun aboutSpoken(mac: Boolean, open: Boolean): String =
        "${aboutHead(mac)}, ${aboutLine(mac)}, ${if (open) "expanded" else "collapsed"}"

    /** The Motion check's result shown on the card itself, outside the folded details: only a fix to tap. */
    fun motionFixOnCard(check: MotionCheck): String? = check.result.takeIf { check.fix != null }

    /**
     * Found and fixing week 9, A11 (g18 8): Appearance sits in a Settings box, which is already a card, yet each of its
     * choices (Theme, Motion, Done tasks, News ticker) was drawn as a raised card inside it, with the line saying what it
     * does loose under it and titles in three sizes. Its choices are now the box's own rows: flat, parted by the box's
     * faint line, the title in the rows' weight and the line inside the row it explains; About this phone is one more
     * such row.
     */
    const val ROWS_FLAT = true

    /**
     * Found and fixing week 9, A11 (g18 7): About this phone's Motion check was a bare two-column table (label left, value
     * on the far edge) between the result and the build. It now reads as one line at its dots under the result, the
     * line breaking only between facts.
     */
    fun motionCheckFacts(check: MotionCheck): String {
        // Found and fixing week 10, A5 (g20 4): "Navilife Motion: Subtle" said again what the result line above it says
        // ("Animations on · Subtle"), and "Phone's animation scale: 1× · Power saving: Off" read as developer output. The
        // line now names only the device's own settings, in plain words, under the result: "This phone: animations at
        // normal speed · power saving off" · "This Mac: Reduce Motion off · Low Power Mode off".
        val mac = check.rows.any { it.label == MAC_REDUCE }
        val facts = check.rows.drop(1).map { plainFact(it) }
        return "${if (mac) "This Mac" else "This phone"}: " + facts.joinToString(" · ")
    }

    private const val MAC_REDUCE = "Reduce Motion"

    private fun plainFact(row: MotionCheckRow): String {
        val onOff = row.value.lowercase()
        return when (row.label) {
            "Phone's animation scale" -> when (row.value) {
                "1×" -> "animations at normal speed"
                "Unknown" -> "animation speed not known"
                else -> if (row.value.startsWith("Off")) "animations removed" else "animations at ${row.value} speed"
            }
            "Power saving" -> "power saving $onOff"
            else -> "${row.label} $onOff"
        }
    }
}
