package os.meka.backend

import io.ktor.client.request.post
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.HeldMessageFields
import os.meka.core.sync.FieldValue
import os.meka.core.sync.Hlc
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.Op
import os.meka.core.sync.PushRequest
import os.meka.core.sync.ServerOpStore
import os.meka.core.wire.WireCodec
import java.sql.SQLException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The move's maintenance flag (hosting cost cut, step 3 slice 3b): a read-only database answers 503, not 500. */
class MovingTest {
    private val devices = InMemoryDeviceRegistry()
    private val foldSecret = devices.enrol("hh", "fold")
    private val foldKey = TestDeviceKey().also { devices.registerKey(DeviceIdentity("hh", "fold"), it.publicB64) }

    private fun readOnly() = SQLException("ERROR: cannot execute INSERT in a read-only transaction", "25006")

    /** A store whose writes fail as a frozen Postgres's do; [fail] picks the failure. */
    private class Frozen(private val fail: () -> Throwable) : ServerOpStore by InMemoryServerOpStore() {
        override fun <T> transaction(block: () -> T): T = throw fail()
        override fun append(op: Op): Long = throw fail()
    }

    @Test
    fun spotsTheRefusalHoweverItIsWrapped() {
        assertTrue(Moving.isReadOnlyRefusal(readOnly()))
        assertTrue(Moving.isReadOnlyRefusal(RuntimeException("pool", IllegalStateException("tx", readOnly()))))
        assertTrue(Moving.isReadOnlyRefusal(SQLException("batch", "08000").apply { nextException = readOnly() }))
        assertFalse(Moving.isReadOnlyRefusal(SQLException("duplicate key", "23505")))
        assertFalse(Moving.isReadOnlyRefusal(IllegalStateException("other")))
        // A cause loop ends.
        val a = RuntimeException("a"); val b = RuntimeException("b", a); a.initCause(b)
        assertFalse(Moving.isReadOnlyRefusal(a))
    }

    private fun pushBody(): String {
        val op = Op("m1", "hh", EntityTypes.HELD_MESSAGE, "x", HeldMessageFields.CLEARED, FieldValue.Bool(true), Hlc(1_000, 0, "fold"), emptyList(), "fold")
        return WireCodec.encodePushRequest(PushRequest("hh", "fold", listOf(op)))
    }

    @Test
    fun aWriteWhileMovingIsToldToComeBackLater() = testApplication {
        application { mekaSync(Frozen { RuntimeException("wrapped", readOnly()) }, devices) }
        val body = pushBody()
        val r = client.post("/v1/sync/push") { with(foldKey) { signed(foldSecret, "/v1/sync/push", body) } }
        assertEquals(HttpStatusCode.ServiceUnavailable, r.status)
        assertEquals(Moving.RETRY_AFTER_SECONDS.toString(), r.headers[HttpHeaders.RetryAfter])
        assertEquals(Moving.REPLY, r.bodyAsText())
    }

    @Test
    fun anyOtherDatabaseFaultIsStillAnInternalError() = testApplication {
        application { mekaSync(Frozen { SQLException("disk full", "53100") }, devices) }
        val body = pushBody()
        val r = client.post("/v1/sync/push") { with(foldKey) { signed(foldSecret, "/v1/sync/push", body) } }
        assertEquals(HttpStatusCode.InternalServerError, r.status)
        assertEquals("internal error", r.bodyAsText())
    }
}
