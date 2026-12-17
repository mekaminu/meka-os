package os.meka.android.designsystem

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Walk-through 2026-12-06, A15 rest (text-only actions drawn small; g6 14, g9 12): Date night's "Turn off" and the
 * running routine's "Stop" were drawn in the third grey and read as switched off, and so was every bare "Remove", "×",
 * "Clear", "Not now", "Not for me" and "Turn spam protection off…" on the pages and sheets. A word you tap is never the
 * faintest ink: it is the secondary grey (or gold, or red), on the Fold and the Mac alike. The third grey stays for words
 * you read (notes, meta lines), for an action that is switched off (its own `enabled`/`disabled`), for the ⓘ glyph, and
 * for a hidden event's dimmed title and Today's "more done" line, which are content you open, not actions.
 *
 * The scan reads both apps' sources: on the Fold every `Text(…)` call that is itself clickable, on the Mac every
 * `Button("…")` with its trailing closure and modifier chain.
 */
class TextActionInkTest {
    private fun close(src: String, from: Int, open: Char, shut: Char): Int {
        var d = 1
        var i = from
        while (d > 0 && i < src.length) {
            when (src[i]) { open -> d++; shut -> d-- }
            i++
        }
        return i
    }

    private val foldContent = listOf("MoneyTabs.INFO", "event.title", "Text(more", "id != null", "MoneyClear.USE")
    private val macContent = listOf("Button(more)")

    private fun foldFaint(src: String): List<String> =
        Regex("(?<![\\w.])Text\\(").findAll(src).mapNotNull { m ->
            val call = src.substring(m.range.first, close(src, m.range.last + 1, '(', ')'))
            val taps = Regex("clickable\\(|wordsTap\\(|combinedClickable\\(|toggleable\\(").containsMatchIn(call)
            if (taps && "textTertiary" in call && "enabled" !in call && foldContent.none { it in call }) call.take(80) else null
        }.toList()

    private fun macFaint(src: String): List<String> =
        Regex("(?<![\\w.])Button\\((?!action:)").findAll(src).mapNotNull { m ->
            var end = close(src, m.range.last + 1, '(', ')')
            val head = src.substring(m.range.first, end)
            var j = end
            while (j < src.length && (src[j] == ' ' || src[j] == '\t')) j++
            if (j < src.length && src[j] == '{') { end = close(src, j + 1, '{', '}'); j = end }
            while (true) {
                var k = j
                while (k < src.length && src[k].isWhitespace()) k++
                val mod = Regex("^\\.(\\w+)\\(").find(src.substring(k, minOf(src.length, k + 60))) ?: break
                j = close(src, k + mod.range.last + 1, '(', ')')
                if (j < src.length && src[j] == '{') j = close(src, j + 1, '{', '}')
            }
            val chain = src.substring(end, j)
            val faint = Regex("\\.foregroundStyle\\([^\\n]*textTertiary").containsMatchIn(chain)
            if (faint && "disabled" !in chain && "goal == nil" !in chain && macContent.none { it in head }) head.take(80) else null
        }.toList()

    private fun sources(dir: String, ext: String) = File(dir).walkTopDown().filter { it.extension == ext }.toList()

    @Test
    fun aWordYouTapIsNeverTheFaintestInkOnTheFold() {
        val files = sources("src/main/kotlin", "kt")
        assertTrue(files.size > 100, "the Fold's sources weren't found")
        val bad = files.flatMap { f -> foldFaint(f.readText()).map { "${f.name}: $it" } }
        if (bad.isNotEmpty()) fail("text actions in the third grey:\n" + bad.joinToString("\n"))
    }

    @Test
    fun aWordYouTapIsNeverTheFaintestInkOnTheMac() {
        val files = sources("../../macos/MekaOS", "swift")
        assertTrue(files.size > 50, "the Mac's sources weren't found")
        val bad = files.flatMap { f -> macFaint(f.readText()).map { "${f.name}: $it" } }
        if (bad.isNotEmpty()) fail("text buttons in the third grey:\n" + bad.joinToString("\n"))
    }

    /**
     * Week 8, A15 (slices 46–48): Undo, Remove, Forget and × are drawn pills on every page, never bare small words. Only
     * a message bar's Undo stays a word (the app's undo bar and Money's, whose bar is the raised shape).
     */
    private val bars = listOf("EventActionsUi.kt", "MoneyCategoriesUi.kt")

    private fun foldBare(src: String): List<String> =
        Regex("(?<![\\w.])(Text|Action|TextAction)\\(\\s*\"(Undo|×|✕|Remove|Forget)\"").findAll(src).map { it.value }.toList()

    private fun macBare(src: String): List<String> =
        Regex("(?<![\\w.])Button\\(\"(Undo|×|Remove|Forget)\"").findAll(src).mapNotNull { m ->
            // A context menu's items are the system's to draw.
            val before = src.substring(maxOf(0, m.range.first - 900), m.range.first)
            val menu = before.lastIndexOf(".contextMenu {")
            if (menu >= 0 && before.substring(menu).let { t -> t.count { it == '{' } > t.count { it == '}' } }) return@mapNotNull null
            var end = close(src, src.indexOf('(', m.range.first) + 1, '(', ')')
            while (src[end] == ' ') end++
            if (src[end] == '{') end = close(src, end + 1, '{', '}')
            if ("mekaSlimPill(" in src.substring(end, minOf(src.length, end + 160))) null else m.value
        }.toList()

    @Test
    fun undoAndRemoveAreNeverBareWords() {
        val fold = sources("src/main/kotlin", "kt").filter { it.name !in bars }.flatMap { f -> foldBare(f.readText()).map { "${f.name}: $it" } }
        val mac = sources("../../macos/MekaOS", "swift").flatMap { f -> macBare(f.readText()).map { "${f.name}: $it" } }
        if ((fold + mac).isNotEmpty()) fail("bare small words to tap, not pills:\n" + (fold + mac).joinToString("\n"))
        assertTrue(foldBare("Text(\n \"Undo\", style = x)").isNotEmpty())
        assertTrue(macBare("Button(\"Undo\") { undo() }\n    .buttonStyle(.plain)").isNotEmpty())
        assertTrue(macBare("Button(\"Undo\") { undo() }\n    .mekaSlimPill(ink, fill: f)").isEmpty())
    }

    /**
     * Week 8, A15 (slice 49): the last worded actions (a goal's Finished and Delete, a session's Went, Lists' rows, the
     * task sheet's Delete, Mail's Reconnect and Disconnect, Study's and Money's data sheet) are pills, so no `Text` the
     * hand taps says one of them on a bare background.
     */
    private val pillWords = Regex(
        "^Text\\(\\s*(\"(Went|Didn't go|Finished|Delete|Kept|Chased)\"|MailAccountRules\\.(DISCONNECT|KEEP|DELETE_DATA)|" +
            "MailSenderPanelRules\\.(OPEN|UNSUBSCRIBE)|StudyRules\\.(CANCEL|DONE|RESTORE|ADD_LESSON|ADD_MODULE)|MoneyRules\\.(IMPORT|DELETE_ALL)|" +
            "MoneyMore\\.EXPORT|MoneyAccountList\\.(REMOVE|REMOVE_YES|CANCEL|IMPORT)|" +
            // Slice 50: a Money category, spam calls, Handle this, Today's Reconnect and crash lines, a Google event's Delete anyway.
            "\"(Reconnect|Delete anyway|Turn off|Turn spam protection off…)\"|MoneyOwnCategories\\.(DELETE|DELETE_YES|KEEP|CANCEL)|" +
            "FormFillRules\\.(COPY|COPY_ALL)|BlockedCallerRules\\.(BLOCK_LABEL|REPORT_LABEL)|SuspectedSpamRules\\.NOT_SPAM_LABEL|" +
            "(os\\.meka\\.core\\.domain\\.)?WorkPageGold\\.(UNBLOCK|SPAM_ON|KEEP_ON)|CrashNote\\.(COPY|DISMISS))",
    )

    private fun foldBareAction(src: String): List<String> =
        Regex("(?<![\\w.])Text\\(").findAll(src).mapNotNull { m ->
            val call = src.substring(m.range.first, close(src, m.range.last + 1, '(', ')'))
            val taps = Regex("clickable\\(|wordsTap\\b").containsMatchIn(call)
            if (taps && "background(" !in call && pillWords.containsMatchIn(call)) call.take(80) else null
        }.toList()

    @Test
    fun theLastWordedActionsArePills() {
        val bad = sources("src/main/kotlin", "kt").flatMap { f -> foldBareAction(f.readText()).map { "${f.name}: $it" } }
        if (bad.isNotEmpty()) fail("bare words to tap, not pills:\n" + bad.joinToString("\n"))
        assertTrue(foldBareAction("Text(\"Delete\", modifier = Modifier.wordsTap { go() })").isNotEmpty())
        assertTrue(foldBareAction("Text(\"Delete\", modifier = Modifier.background(c).clickable { go() })").isEmpty())
        assertTrue(foldBareAction("Text(\"Delete\", style = x)").isEmpty())
        assertTrue(foldBareAction("Text(os.meka.core.domain.WorkPageGold.KEEP_ON, modifier = Modifier.clickable(role = r) { go() })").isNotEmpty())
    }

    @Test
    fun theScanCatchesTheTurnOffItWasWrittenFor() {
        val fold = """Text(
            DateNightRules.OFF_LABEL, style = MekaType.caption, color = Meka.colors.textTertiary,
            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onOff).minTouch(),
        )"""
        assertTrue(foldFaint(fold).isNotEmpty())
        assertTrue(foldFaint(fold.replace("textTertiary", "textSecondary")).isEmpty())
        assertTrue(foldFaint("Text(x, color = if (on) a else Meka.colors.textTertiary, modifier = Modifier.clickable(enabled = on) {})").isEmpty())
        val mac = """Button(RoutineRules.shared.STOP) { model.stopRoutineRun(id) }
                .buttonStyle(MekaPressStyle())
                .font(MekaType.caption).foregroundStyle(palette.textTertiary)
                .accessibilityLabel("Stop")
            Text(note).foregroundStyle(palette.textTertiary)"""
        assertTrue(macFaint(mac).isNotEmpty())
        assertTrue(macFaint(mac.replaceFirst("palette.textTertiary", "palette.textSecondary")).isEmpty(), "a note after the button isn't its ink")
    }
}
