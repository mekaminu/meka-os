package os.meka.core.domain

import kotlin.math.max
import kotlin.math.min

/**
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g06 6, g16 16): three quiet marks were too faint to read.
 * - In Dark, an empty ring's track (a goal's ring, Goals' fasting tile, Study's ring, Fasting's rings, Today's fasting
 *   ring) was the raised surface or the `track` token on a near-black card, about 1.1 to 1.3:1, so the ring's shape
 *   disappeared until it filled. It is now the track token a quarter of the way to the tertiary ink, at least
 *   [RING_TRACK_MIN]:1 on the page, a card and a raised card.
 * - In Dark, a day not ticked (a goal's and a habit's small dot) was the raised surface, about 1.1:1 on its card. It is
 *   now the track token [EMPTY_DOT_TOWARD_TERTIARY] of the way to the tertiary ink, at least [EMPTY_DOT_MIN]:1, the
 *   floor Light's dot already meets.
 * - Activity's "Why: …" line was the caption size in the third grey, the faintest words on the page; it is now the
 *   second grey, like the detail line above it.
 *
 * Light keeps what it has (the track token for rings, the half-way dot). Non-AI and pure: the Fold and the Mac blend the
 * same amounts and test against the same floors.
 */
object FaintMarks {
    /** How far (0–1) Dark's ring track moves from the track token toward the tertiary ink. */
    const val RING_TRACK_TOWARD_TERTIARY = 0.25f

    /** How far (0–1) Dark's empty dot moves from the track token toward the tertiary ink. */
    const val EMPTY_DOT_TOWARD_TERTIARY = 0.55f

    /** Light's empty dot: half way, as since walk-through 2026-12-13 A11. */
    const val LIGHT_EMPTY_DOT_TOWARD_TERTIARY = 0.5f

    /** The least contrast an empty ring's track has on the page and on either card, in both themes. */
    const val RING_TRACK_MIN = 1.5

    /** The least contrast a day-not-ticked dot has on the page and on either card, in both themes. */
    const val EMPTY_DOT_MIN = 2.4

    /** Activity's "Why:" line reads in the second grey (was the third). */
    const val ACTIVITY_WHY_IS_TERTIARY = false

    /** How far an empty ring's track moves toward the tertiary ink in the theme ([dark]). */
    fun ringTrackToward(dark: Boolean): Float = if (dark) RING_TRACK_TOWARD_TERTIARY else 0f

    /** How far a day-not-ticked dot moves toward the tertiary ink in the theme ([dark]). */
    fun emptyDotToward(dark: Boolean): Float = if (dark) EMPTY_DOT_TOWARD_TERTIARY else LIGHT_EMPTY_DOT_TOWARD_TERTIARY

    /** WCAG contrast of two relative luminances (0–1). */
    fun contrast(a: Double, b: Double): Double = (max(a, b) + 0.05) / (min(a, b) + 0.05)
}
