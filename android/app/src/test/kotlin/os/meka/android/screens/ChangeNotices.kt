package os.meka.android.screens

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.snapshots.Snapshot
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Tells Compose, through the main looper, that state changed outside a composition (a tap's `open = true`), as Compose's
 * own notifier does on the phone, but made afresh for each test.
 *
 * Compose starts its notifier once per process, on `AndroidUiDispatcher.Main`, which posts one message at a time and
 * remembers that it has. Robolectric empties the main looper between tests: a message still queued then (a core thread
 * writing state as a test ends) is lost while the dispatcher goes on waiting for it, so for the rest of the test JVM a
 * tap made with the clock held still never redraws unless something else does. That is how the same 17 tap tests of
 * Vault, Watch and Work failed together, with nothing wrong in the app (ci runs 49087261485 and 49422515826).
 *
 * Nothing is hidden from a test by this: the phone has the same notifier, and telling Compose twice does nothing.
 */
class ChangeNotices private constructor(private val main: Handler) {
    private val told = AtomicBoolean(false)
    private val tell = Runnable {
        told.set(false)
        Snapshot.sendApplyNotifications()
    }
    private val watching = Snapshot.registerGlobalWriteObserver { if (told.compareAndSet(false, true)) main.post(tell) }

    fun stop() {
        watching.dispose()
        main.removeCallbacks(tell)
    }

    companion object {
        /** Null in a plain JVM test, which has no Android looper (and no Compose to tell). */
        fun start(): ChangeNotices? =
            runCatching { Looper.getMainLooper() }.getOrNull()?.let { ChangeNotices(Handler(it)) }
    }
}
