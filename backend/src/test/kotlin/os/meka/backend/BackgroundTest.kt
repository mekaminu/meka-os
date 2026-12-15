package os.meka.backend

import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Duration
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The stuck reading of 2026-12-09: a hung account or answer never holds up the rest, and the deploy says where it is. */
class BackgroundTest {
    @Test
    fun aHungAccountIsLeftBehindAndTheNextOneRuns() {
        var t = 0L
        val runs = AccountRuns(limitMs = 50, stuckMs = 1_000, now = { t })
        val never = CountDownLatch(1)
        val ended = CountDownLatch(1)
        var stuck = 0
        var starts = 0
        val hung: () -> Unit = { starts++; try { never.await() } finally { ended.countDown() } }
        assertFalse(runs.run("a", "Personal outlook", { stuck++ }, hung))
        var read = false
        assertTrue(runs.run("b", "Personal gmail") { read = true })
        assertTrue(read)
        // Still going at the next turn: not started twice, named in the report with its place, not yet called stuck.
        t = 500
        assertFalse(runs.run("a", "Personal outlook", { stuck++ }, hung))
        assertEquals(1, starts)
        assertEquals(0, stuck)
        val line = runs.report().orEmpty()
        assertTrue(line.startsWith("Personal outlook ${LoopBoard.RUNNING} 0 s (BackgroundTest."), line)
        // Past the limit: said once, and the wait is ended.
        t = 1_000
        assertFalse(runs.run("a", "Personal outlook", { stuck++ }, hung))
        assertEquals(1, stuck)
        assertTrue(ended.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun anAccountsFailureStaysItsOwnAndItRunsAgain() {
        val runs = AccountRuns(limitMs = 5_000)
        assertTrue(runs.run("a", "x") { error("no") })
        var again = false
        assertTrue(runs.run("a", "x") { again = true })
        assertTrue(again)
        assertNull(runs.report())
    }

    @Test
    fun theBoardSaysWhenEachLoopLastFinished() {
        var t = 0L
        val board = LoopBoard { t }
        assertEquals("no turn yet", board.report())
        board.turn("bank") { assertEquals("bank on its first turn", board.report()) }
        assertFailsWith<IllegalStateException> { board.turn("trading") { error("no") } }
        t = 90_000
        assertEquals("bank 1 min ago · trading 1 min ago", board.report())
        board.turn("bank") {
            t += 3 * 60_000
            assertTrue(board.report().startsWith("bank ${LoopBoard.RUNNING} 3 min ("), board.report())
        }
    }

    @Test
    fun anAnswerThatStopsHalfwayFailsInsteadOfHanging() {
        ServerSocket(0).use { server ->
            val done = CountDownLatch(1)
            val serving = Thread.ofPlatform().daemon().start {
                runCatching {
                    server.accept().use { s ->
                        s.getOutputStream().apply { write("HTTP/1.1 200 OK\r\nContent-Length: 10\r\n\r\nab".toByteArray()); flush() }
                        done.await()
                    }
                }
            }
            val req = HttpRequest.newBuilder(URI("http://127.0.0.1:${server.localPort}/")).timeout(Duration.ofSeconds(1)).GET().build()
            val began = System.nanoTime()
            assertFailsWith<HttpTimeoutException> {
                HttpClient.newHttpClient().sendWithin(req, HttpResponse.BodyHandlers.ofString(), body = Duration.ofMillis(200))
            }
            assertTrue(System.nanoTime() - began < 10_000_000_000L)
            done.countDown()
            serving.join(5_000)
        }
    }
}
