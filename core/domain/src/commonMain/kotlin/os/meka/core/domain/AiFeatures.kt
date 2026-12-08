package os.meka.core.domain

/**
 * Where Navilife's AI stands, as the device last heard from its server ([AskRules.statusView]): answering, switched
 * off, this month's budget used up, not answering (a failure or a refused key), or not reached at all.
 */
enum class AiMode { ON, OFF, OVER, FAILING, OFFLINE, NOT_CONNECTED }

/**
 * The features that ask Navilife's AI, each with what still happens without it (build plan V1, AI layer completeness:
 * "every AI feature shows a clear line when AI is off, over budget or offline, with the deterministic fallback where
 * there is one"). [fallback] is what the person gets instead, said plainly, for Settings' list; [instead] is the same as
 * a sentence, for the line under the feature itself (walk-through 2026-11-15 A16: "… is connected · read from your day as
 * it is …" didn't read as a sentence).
 */
enum class AiFeature(val label: String, val fallback: String, val instead: String) {
    ASK("Ask and Talk", "adding a task or shopping, your fast, money questions, help and Search still answer on this device",
        "Adding a task or shopping, your fast, money questions, help and Search still answer on this device."),
    BRIEF("Morning brief", "read from your day as it is, in Navilife's own words",
        "Your brief is read from your day as it is, in Navilife's own words."),
    DRAFTS("Drafted replies", "nothing is drafted · write your reply in the editor and Send works as usual",
        "Nothing is drafted, so write your reply in the editor and Send works as usual."),
    CHASES("Chases", "the plain chase is offered, for you to change and send",
        "The plain chase is offered, for you to change and send."),
    HANDLE_THIS("Handle this", "nothing is read · share it again once the AI is back",
        "Nothing is read, so share it again once the AI is back."),
    VOICE_NOTES("Voice notes", "kept with your words · Make cards on the note once the AI is back",
        "Notes are kept with your words; tap Make cards on the note once the AI is back."),
    MESSAGES("Messages", "groups still go to the digest · no replies are drafted",
        "Groups still go to the digest, and no replies are drafted."),
    CALLS("Call assistant", "messages still come with their words, without the one-line summary",
        "Messages still come with their words, without the one-line summary."),
}

/** One row of Settings' "what still works" list: "Morning brief" · "read from your day as it is…". */
data class AiFallbackLine(val label: String, val detail: String)

/**
 * The line each AI feature shows while the AI can't answer, and Settings' list of what still works. Non-AI, pure;
 * nothing is stored. While the AI answers there is no line at all.
 */
object AiFeatureRules {
    /**
     * Walk-through 2026-12-06 A15: a feature's line is help, so it sits behind an ⓘ beside the feature (unfolding under it
     * on the Fold, a popover on the Mac), never as open sentences on the page. The ⓘ shows only while there is a line.
     */
    const val INFO_TITLE = "Without Navilife's AI"
    /** The ⓘ read aloud: "Without Navilife's AI: Morning brief". */
    fun infoSpoken(feature: AiFeature): String = "$INFO_TITLE: ${feature.label}"

    /** The mode from the server's status: [state] on · off · anything else failing; [level] over when the budget's spent. */
    fun mode(state: String, level: String?, keyRefused: Boolean): AiMode = when {
        state == "off" -> AiMode.OFF
        keyRefused -> AiMode.FAILING
        level == "over" -> AiMode.OVER
        state == "on" -> AiMode.ON
        else -> AiMode.FAILING
    }

    /** What comes before a feature's fallback: "Navilife's AI is off". Null while it answers. */
    fun prefix(mode: AiMode): String? = when (mode) {
        AiMode.ON -> null
        AiMode.OFF -> "Navilife's AI is off"
        AiMode.OVER -> "This month's AI budget is used up till the 1st"
        AiMode.FAILING -> "Navilife's AI isn't answering"
        AiMode.OFFLINE -> "Can't reach Navilife's AI just now"
        AiMode.NOT_CONNECTED -> "This device isn't connected to Navilife's AI yet"
    }

    /**
     * The feature's line, two plain sentences: "Navilife's AI is off. Your brief is read from your day as it is, in
     * Navilife's own words." Null while the
     * AI answers, or before the device has heard anything ([view] null): nothing is said until it knows.
     */
    fun line(feature: AiFeature, view: AiStatusView?): String? {
        val p = prefix(view?.mode ?: return null) ?: return null
        return "$p. ${feature.instead}"
    }

    /** Over Settings' list: "While it's off" · "Until the 1st" · …; null while it answers. */
    fun heading(mode: AiMode): String? = when (mode) {
        AiMode.ON -> null
        AiMode.OFF -> "While it's off"
        AiMode.OVER -> "Until the 1st"
        AiMode.FAILING -> "Until it answers again"
        AiMode.OFFLINE -> "While it can't be reached"
        // Walk-through A16: the line above already says "Ask works once this device is connected".
        AiMode.NOT_CONNECTED -> "Until then"
    }

    /** Settings' list of what each feature does instead; empty while the AI answers. */
    fun fallbacks(mode: AiMode): List<AiFallbackLine> =
        if (mode == AiMode.ON) emptyList() else AiFeature.entries.map { AiFallbackLine(it.label, it.fallback) }

    /** [view] with its [mode] and, unless it answers, the heading and list of what still works. */
    fun withMode(view: AiStatusView, mode: AiMode): AiStatusView =
        view.copy(mode = mode, fallbackHeading = heading(mode), fallbacks = fallbacks(mode))
}
