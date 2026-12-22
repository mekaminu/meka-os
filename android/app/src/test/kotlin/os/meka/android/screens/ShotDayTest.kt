package os.meka.android.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import os.meka.core.domain.CivilDate
import java.io.File
import java.time.Instant
import java.time.ZoneId

/**
 * Walk-through 2026-12-20 A6 (g01 17): Needs you's shots mixed October and December, the decide shots standing on
 * Mon 14 Dec beside siblings on Wed 21 Oct. Every shot stands on [ShotLife.DAY]; this pins the day and keeps a December
 * date out of Needs you's shots.
 */
class ShotDayTest {
    @Test
    fun theShotsDayIsWednesday21OctoberAndNowIs1715InLondon() {
        assertEquals(CivilDate.toEpochDay(2026, 10, 21), ShotLife.DAY)
        val at = Instant.ofEpochMilli(ShotLife.NOW_MS).atZone(ZoneId.of("Europe/London")).toLocalDateTime()
        assertEquals("2026-10-21T17:15", at.toString())
    }

    @Test
    fun noNeedsYouShotDrawsADecemberDay() {
        val dir = File("src/test/kotlin/os/meka/android/screens")
        val files = dir.listFiles { f -> f.name.startsWith("NeedsYou") && f.name.endsWith("ScreensTest.kt") }.orEmpty()
        if (files.size < 10) fail("found only ${files.size} Needs you shot tests in ${dir.absolutePath}")
        val december = Regex("""\b\d{1,2} Dec\b|December|toEpochDay\(2026, 12\b""")
        val found = files.flatMap { f ->
            f.readLines().withIndex()
                .filter { (_, line) -> !line.trimStart().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") } }
                .filter { (_, line) -> december.containsMatchIn(line.substringBefore("//")) }
                .map { (i, line) -> "${f.name}:${i + 1}: ${line.trim()}" }
        }
        if (found.isNotEmpty()) fail("Needs you's shots draw a December day beside the shots' Wed 21 Oct:\n" + found.joinToString("\n"))
    }
}
