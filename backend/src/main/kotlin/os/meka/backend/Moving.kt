package os.meka.backend

import java.sql.SQLException

/**
 * Hosting cost cut, step 3 slice 3b (Meka 2027-01-01): while Navilife moves to the small server, the `move` workflow
 * makes the old database read-only for every new session (infra/server/move-dump.sh, MOVE_MODE=freeze). A write then
 * fails with SQLState 25006 ("cannot execute … in a read-only transaction"); the server answers it with 503 and a
 * Retry-After, so the phones and the Mac keep the change queued and send it again once the new server has taken over,
 * instead of a 500 that reads as a fault.
 */
object Moving {
    /** Postgres's read_only_sql_transaction. */
    const val READ_ONLY_SQL_STATE = "25006"
    const val RETRY_AFTER_SECONDS = 120
    const val REPLY = "Navilife is moving to its new server; try again in a few minutes"

    /** True when [e], or anything it was caused by (or a chained SQL exception), is a refused read-only write. */
    fun isReadOnlyRefusal(e: Throwable): Boolean {
        val seen = HashSet<Throwable>()
        var t: Throwable? = e
        while (t != null && seen.add(t)) {
            if (t is SQLException) {
                var s: SQLException? = t
                while (s != null) {
                    if (s.sqlState == READ_ONLY_SQL_STATE) return true
                    s = s.nextException
                }
            }
            t = t.cause
        }
        return false
    }
}
