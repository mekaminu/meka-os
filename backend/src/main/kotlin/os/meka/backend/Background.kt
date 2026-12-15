package os.meka.backend

import java.util.concurrent.ConcurrentHashMap

/**
 * What the server's background loops are doing (the stuck reading of 2026-12-09): when each last finished a turn and,
 * while one is running, for how long and at which line of Navilife's code, for the publish job's "Background reading"
 * notice. In memory only; loop names and code places, never an address, a name or a figure.
 *
 * The loops run on platform threads, never virtual ones: on JDK 21 a virtual thread that waits inside a `synchronized`
 * block holds its carrier, and this task's share of a CPU gives it one or two carriers for everything, so a single
 * hung read could stop every loop.
 */
class LoopBoard(private val now: () -> Long = System::currentTimeMillis) {
    private class Loop {
        @Volatile var startedAtMs: Long? = null
        @Volatile var doneAtMs: Long? = null
        @Volatile var thread: Thread? = null
    }

    private val loops = ConcurrentHashMap<String, Loop>()

    /** Runs one turn of the loop [name] on the calling thread, noting when it began and ended (a failure ends it too). */
    fun <T> turn(name: String, block: () -> T): T {
        val l = loops.computeIfAbsent(name) { Loop() }
        l.thread = Thread.currentThread()
        l.startedAtMs = now()
        try {
            return block()
        } finally {
            l.startedAtMs = null
            l.thread = null
            l.doneAtMs = now()
        }
    }

    /** "bank 1 min ago · mail and calendars running 12 min (Integrations.syncAll:570, …)"; "no turn yet" before any. */
    fun report(): String {
        val t = now()
        if (loops.isEmpty()) return "no turn yet"
        return loops.toSortedMap().map { (name, l) ->
            val started = l.startedAtMs
            val done = l.doneAtMs
            when {
                started != null && t - started >= SLOW_MS -> "$name $RUNNING ${age(t - started)} (${place(l.thread)})"
                done != null -> "$name ${age(t - done)} ago"
                else -> "$name on its first turn"
            }
        }.joinToString(" · ")
    }

    companion object {
        /** The server's own board. */
        val shared = LoopBoard()

        /** The word that makes the notice a warning. */
        const val RUNNING = "still running after"
        const val SLOW_MS = 2 * 60_000L

        fun age(ms: Long): String = if (ms < 60_000) "${(ms / 1000).coerceAtLeast(0)} s" else if (ms < 120 * 60_000L) "${ms / 60_000} min" else "${ms / 3_600_000} h"

        /**
         * Where [thread] is: the newest line of Navilife's own code on its stack and what it's in right now
         * ("Integrations.autopilot:2015, in SocketDispatcher.read0"), so a wait can be told from a spin. Code only.
         */
        fun place(thread: Thread?): String {
            val stack = thread?.stackTrace?.takeIf { it.isNotEmpty() } ?: return "just ended"
            fun name(e: StackTraceElement) = e.className.substringAfterLast('.').substringBefore('$') + "." + e.methodName.substringBefore('$')
            val ours = stack.firstOrNull { it.className.startsWith("os.meka") }
            val top = stack.first()
            return (ours?.let { name(it) + ":" + it.lineNumber } ?: "no code of ours") + (if (top !== ours) ", in " + name(top) else "")
        }
    }
}

/**
 * One account's check at a time, each on its own thread, so an account that hangs never holds up the ones after it:
 * [run] waits at most [limitMs] for it and then moves on, leaving it to finish. An account whose last check is still
 * going isn't started again; once that check is [stuckMs] old, [run] says so through its `onStuck` (once) and
 * interrupts it, which ends a wait on the network.
 */
class AccountRuns(
    private val limitMs: Long = 2 * 60_000L,
    private val stuckMs: Long = 15 * 60_000L,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Run(val label: String, val startedAtMs: Long, val thread: Thread) {
        @Volatile var said = false
    }

    private val runs = ConcurrentHashMap<String, Run>()

    /** Runs [job] for the account [id]; true when it finished within the limit. Its failures stay its own. */
    fun run(id: String, label: String, onStuck: () -> Unit = {}, job: () -> Unit): Boolean {
        val last = runs[id]
        if (last != null && last.thread.isAlive) {
            if (now() - last.startedAtMs >= stuckMs) {
                if (!last.said) {
                    last.said = true
                    System.err.println("account check stuck: $label at ${LoopBoard.place(last.thread)}")
                    runCatching(onStuck)
                }
                last.thread.interrupt()
            }
            return false
        }
        val thread = Thread.ofPlatform().daemon().name("account-check").unstarted { runCatching(job) }
        runs[id] = Run(label, now(), thread)
        thread.start()
        thread.join(limitMs)
        return !thread.isAlive
    }

    /** "Personal outlook still running after 12 min (MailSortRules.sort:210, in Pattern.match)"; null when none is slow. */
    fun report(): String? {
        val t = now()
        return runs.values.filter { it.thread.isAlive && t - it.startedAtMs >= limitMs }.sortedBy { it.startedAtMs }
            .joinToString(" · ") { "${it.label} ${LoopBoard.RUNNING} ${LoopBoard.age(t - it.startedAtMs)} (${LoopBoard.place(it.thread)})" }
            .takeIf { it.isNotEmpty() }
    }
}
