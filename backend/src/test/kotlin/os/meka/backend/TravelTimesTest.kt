package os.meka.backend

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import os.meka.backend.integrations.GoogleMapsKey
import os.meka.backend.integrations.GoogleRoutes
import os.meka.backend.integrations.InMemoryIntegrationStore
import os.meka.backend.integrations.Integrations
import os.meka.backend.integrations.TokenCipher
import os.meka.backend.integrations.WeatherLocation
import os.meka.backend.integrations.WeatherProvider
import os.meka.core.domain.CivilDate
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.EventActions
import os.meka.core.domain.EventFields
import os.meka.core.domain.FootballRules
import os.meka.core.domain.LocalCalendar
import os.meka.core.domain.MekaSchema
import os.meka.core.domain.Tasks
import os.meka.core.domain.TravelRules
import os.meka.core.domain.AboutYouFields
import os.meka.core.domain.AboutYouRules
import os.meka.core.domain.Household
import os.meka.core.domain.HouseholdNames
import os.meka.core.domain.WeatherForecast
import os.meka.core.domain.CalendarEvents
import os.meka.core.sync.FieldValue
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.Replica
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Weekend football, slice 2b: drive times to the kids' football from Google's Routes API, with traffic. */
class TravelTimesTest {
    private val hour = 3_600_000L
    private val bst = LocalCalendar.fixedOffset(hour)
    private val thu = CivilDate.toEpochDay(2026, 10, 8)
    private fun at(day: Long, h: Int, m: Int = 0) = bst.toEpochMs(day, h * 60 + m)
    private var now = at(thu, 12)

    private val noCipher = object : TokenCipher {
        override fun encrypt(plain: ByteArray, context: Map<String, String>) = plain
        override fun decrypt(cipher: ByteArray, context: Map<String, String>) = cipher
    }

    private val home = WeatherLocation("Lindenbrook", 52.41, -1.51)
    private val weather = object : WeatherProvider {
        override val id = "weather"
        override val label = "Open-Meteo · Lindenbrook"
        override val home = this@TravelTimesTest.home
        override fun forecast(at: WeatherLocation) = WeatherForecast(at.name, emptyList(), emptyList())
        // Drives start from About you's home (release 2 slice 3), looked up by name.
        override fun locate(name: String): WeatherLocation? = home.takeIf { name.equals(it.name, ignoreCase = true) }
    }

    @Test
    fun theRequestCarriesHomesCoordinatesAndThePlaceOnlyAndTheAnswerIsMinutes() {
        val body = Json.parseToJsonElement(GoogleRoutes.request(52.41, -1.51, "Bury Field, Lindenbrook", at(thu + 2, 9, 5))).jsonObject
        assertEquals(setOf("origin", "destination", "travelMode", "routingPreference", "departureTime", "regionCode"), body.keys)
        assertEquals("""{"address":"Bury Field, Lindenbrook"}""", body["destination"].toString())
        assertEquals("""{"location":{"latLng":{"latitude":52.41,"longitude":-1.51}}}""", body["origin"].toString())
        assertEquals("TRAFFIC_AWARE", body["routingPreference"]!!.jsonPrimitive.content)
        assertEquals("2026-10-10T08:05:00Z", body["departureTime"]!!.jsonPrimitive.content)

        assertEquals(26, GoogleRoutes.parse("""{"routes":[{"duration":"1534s"}]}"""))
        assertEquals(1, GoogleRoutes.parse("""{"routes":[{"duration":"0s"}]}"""))
        assertNull(GoogleRoutes.parse("{}"))
        assertNull(GoogleRoutes.parse("""{"routes":[{"duration":"20000s"}]}""")) // over 3 hours: not a football trip
        assertNull(GoogleRoutes.parse("""{"routes":[{"duration":1534}]}"""))
        assertNull(GoogleRoutes.parse("<html>"))

        assertNull(GoogleMapsKey.parse("{}"))
        assertNull(GoogleMapsKey.parse("""{"api_key":""}"""))
        assertNull(GoogleMapsKey.parse("""{"api_key":"has spaces in it which is wrong"}"""))
        assertEquals("AIzaSyA-0123456789abcdefghijklmnopqrstu", GoogleMapsKey.parse("""{"api_key":" AIzaSyA-0123456789abcdefghijklmnopqrstu "}"""))

        // The key goes in a header, the field mask asks for the duration only, and a refusal is a failure.
        var headers = emptyMap<String, String>()
        val routes = GoogleRoutes({ "AIzaKEY-123456789012345678901" }, { url, h, _ ->
            assertEquals(GoogleRoutes.URL, url); headers = h; 200 to """{"routes":[{"duration":"1500s"}]}"""
        })
        assertEquals(25, routes.driveMinutes(52.41, -1.51, "Bury Field", now))
        assertEquals("routes.duration", headers["X-Goog-FieldMask"])
        assertEquals("AIzaKEY-123456789012345678901", headers["X-Goog-Api-Key"])
        assertTrue(runCatching { GoogleRoutes({ "k".repeat(30) }, { _, _, _ -> 403 to "{}" }).driveMinutes(0.0, 0.0, "x", now) }.isFailure)
        assertFalse(GoogleRoutes({ null }, { _, _, _ -> error("never asked") }).configured())
    }

    @Test
    fun fixturesGetTheirDriveOnTheDevicesAndWithoutTheKeyNothingIsSent() {
        val ops = InMemoryServerOpStore()
        val store = InMemoryIntegrationStore(knownHouseholds = listOf("home"))
        var key: String? = null
        val asked = mutableListOf<Triple<Double, String, Long>>()
        var drive = 1500
        val routes = GoogleRoutes({ key }, { _, _, body ->
            val o = Json.parseToJsonElement(body).jsonObject
            asked += Triple(o["origin"].toString().let { if ("52.41" in it) 52.41 else 0.0 }, o["destination"]!!.jsonObject["address"]!!.jsonPrimitive.content,
                java.time.Instant.parse(o["departureTime"]!!.jsonPrimitive.content).toEpochMilli())
            200 to """{"routes":[{"duration":"${drive}s"}]}"""
        })
        val woken = mutableListOf<String>()
        val integrations = Integrations(
            store, ops, emptyMap(), { null }, noCipher, "https://meka.example", { now },
            weather = mapOf(weather.id to weather), travel = mapOf(routes.id to routes), calendar = bst, onChanged = { woken += it },
        )

        // A device's replica stands in for the calendar mirror: Saturday's U7s at Bury Field, a dentist, a fixture with no place.
        val r = Replica("home", "fold", HlcClock("fold", { now }), InMemoryReplicaStore(), MekaSchema) { "d" + System.nanoTime() }
        val mirror = Replica("home", "mirror", HlcClock("mirror", { now }), InMemoryReplicaStore(), MekaSchema) { "m" + System.nanoTime() }
        fun event(id: String, title: String, start: Long, place: String?) {
            val fields = linkedMapOf<String, FieldValue>(
                EventFields.TITLE to FieldValue.Text(title), EventFields.START_AT to FieldValue.Int64(start),
                EventFields.END_AT to FieldValue.Int64(start + hour), EventFields.ALL_DAY to FieldValue.Bool(false),
                EventFields.PROVIDER to FieldValue.Text("google"), EventFields.ACCOUNT to FieldValue.Text("meka@gmail.com"),
                EventFields.CALENDAR to FieldValue.Text("Personal"),
            )
            place?.let { fields[EventFields.LOCATION] = FieldValue.Text(it) }
            ops.transaction { mirror.commitLocal(EntityTypes.EVENT, id, fields).forEach { ops.append(it) } }
        }
        // Rule 13, release 2: the household's clubs are in its About you (invented here), which the server reads; the
        // Fold's rules read the same through Household.
        ops.transaction {
            mirror.commitLocal(EntityTypes.HOUSEHOLD_PROFILE, AboutYouRules.ENTITY_ID, mapOf(AboutYouFields.CLUBS to FieldValue.Text("OTFC Lindenbrook United, HRFC"), AboutYouFields.HOME to FieldValue.Text("Lindenbrook")))
                .forEach { ops.append(it) }
        }
        Household.useTyped("", "OTFC Lindenbrook United, HRFC")
        event("ev1", "OTFC U7s v Hilltop", at(thu + 2, 10), "Bury Field, Lindenbrook")
        event("ev2", "Dentist", at(thu + 2, 14), "High St Surgery")
        event("ev3", "HRFC training", at(thu + 1, 18), null)

        // No key: the feed is off, nothing is asked.
        integrations.syncAll()
        assertEquals(TravelRules.STATUS_OFF, store.accounts("home").single { it.provider == TravelRules.PROVIDER }.status)
        assertEquals(emptyList(), asked)

        // Meka pastes the key: the fixture is looked up once, from home's coordinates to its place only.
        key = "AIzaKEY-123456789012345678901"
        integrations.syncAll()
        assertEquals(listOf(Triple(52.41, "Bury Field, Lindenbrook", at(thu + 2, 9, 5))), asked)
        assertEquals("ok", store.accounts("home").single { it.provider == TravelRules.PROVIDER }.status)
        assertEquals(listOf("home"), woken)

        // The Fold reads it and the detail offers "Leave by 09:10 · 25 min drive".
        var cursor = 0L
        fun pull() { val page = ops.after("home", cursor, 10_000); r.applyRemoteBatch(page.map { it.op }); page.lastOrNull()?.let { cursor = it.seq } }
        pull()
        val tasks = Tasks(r, { "t" + System.nanoTime() }, { now })
        val marks = EventActions(r, tasks, { now }, bst).marks()
        val e = CalendarEvents(r).all().single { it.id == "ev1" }
        assertEquals("Leave by 09:10 · 25 min drive", FootballRules.leaveOffer(e, marks, now, bst)?.label)

        // Not again within the day; again from 18:00 on Friday, with the drive's own departure.
        now = at(thu, 20)
        integrations.syncAll()
        assertEquals(1, asked.size)
        now = at(thu + 1, 18, 5)
        drive = 1800
        integrations.syncAll()
        assertEquals(2, asked.size)
        assertEquals(at(thu + 2, 9, 10), asked.last().third)
        pull()
        assertEquals("Leave by 09:05 · 30 min drive", FootballRules.leaveOffer(e, EventActions(r, tasks, { now }, bst).marks(), now, bst)?.label)
        // And an hour before leaving on the day.
        now = at(thu + 2, 8, 6)
        integrations.syncAll()
        assertEquals(3, asked.size)
        assertTrue(r.conflicts(EntityTypes.TRAVEL_TIME).isEmpty())

        // Google failing is the feed's error, tried again at the next pass; the drive already kept stays.
        val failing = Integrations(
            store, ops, emptyMap(), { null }, noCipher, "https://meka.example", { now },
            weather = mapOf(weather.id to weather), calendar = bst,
            travel = mapOf(TravelRules.PROVIDER to GoogleRoutes({ key }, { _, _, _ -> 500 to "{}" })),
        )
        now = at(thu + 2, 8, 30)
        event("ev4", "OTFC U10s v Wexley", at(thu + 3, 11), "Wexley Rec")
        failing.syncAll()
        assertEquals("error", store.accounts("home").single { it.provider == TravelRules.PROVIDER }.status)
        Household.set(HouseholdNames.EMPTY)
    }

    @Test
    fun aHouseholdWithoutClubsInAboutYouHasNoFixturesLookedUp() {
        val ops = InMemoryServerOpStore()
        val store = InMemoryIntegrationStore(knownHouseholds = listOf("home"))
        val asked = mutableListOf<String>()
        val routes = GoogleRoutes({ "AIzaKEY-123456789012345678901" }, { _, _, body -> asked += body; 200 to """{"routes":[{"duration":"1500s"}]}""" })
        val integrations = Integrations(
            store, ops, emptyMap(), { null }, noCipher, "https://meka.example", { now },
            weather = mapOf(weather.id to weather), travel = mapOf(routes.id to routes), calendar = bst,
        )
        // Whatever this process's own household says, the server goes by this household's About you (none here).
        Household.useTyped("", "OTFC")
        val mirror = Replica("home", "mirror", HlcClock("mirror", { now }), InMemoryReplicaStore(), MekaSchema) { "m" + System.nanoTime() }
        ops.transaction {
            mirror.commitLocal(EntityTypes.EVENT, "ev1", mapOf(
                EventFields.TITLE to FieldValue.Text("OTFC U7s v Hilltop"), EventFields.START_AT to FieldValue.Int64(at(thu + 2, 10)),
                EventFields.END_AT to FieldValue.Int64(at(thu + 2, 10) + hour), EventFields.ALL_DAY to FieldValue.Bool(false),
                EventFields.PROVIDER to FieldValue.Text("google"), EventFields.ACCOUNT to FieldValue.Text("meka@gmail.com"),
                EventFields.CALENDAR to FieldValue.Text("Personal"), EventFields.LOCATION to FieldValue.Text("Bury Field, Lindenbrook"),
            )).forEach { ops.append(it) }
        }
        integrations.syncAll()
        Household.set(HouseholdNames.EMPTY)
        // (The test above shows the same fixture looked up once the household's About you names its club.)
        assertEquals(emptyList(), asked)
    }

    /** A household (invented) with one club, home in Lindenbrook, and a server asking [answer] for each place. */
    private inner class World(val answer: (place: String) -> Pair<Int, String>) {
        val ops = InMemoryServerOpStore()
        val store = InMemoryIntegrationStore(knownHouseholds = listOf("home"))
        val asked = mutableListOf<String>()
        private val routes = GoogleRoutes({ "AIzaKEY-123456789012345678901" }, { _, _, body ->
            val place = Json.parseToJsonElement(body).jsonObject["destination"]!!.jsonObject["address"]!!.jsonPrimitive.content
            asked += place
            answer(place)
        })
        val server = Integrations(
            store, ops, emptyMap(), { null }, noCipher, "https://meka.example", { now },
            weather = mapOf(weather.id to weather), travel = mapOf(routes.id to routes), calendar = bst,
        )
        private val mirror = Replica("home", "mirror", HlcClock("mirror", { now }), InMemoryReplicaStore(), MekaSchema) { "m" + System.nanoTime() }

        init {
            ops.transaction {
                mirror.commitLocal(EntityTypes.HOUSEHOLD_PROFILE, AboutYouRules.ENTITY_ID, mapOf(
                    AboutYouFields.CLUBS to FieldValue.Text("OTFC"), AboutYouFields.HOME to FieldValue.Text("Lindenbrook"),
                )).forEach { ops.append(it) }
            }
        }

        fun fixture(id: String, start: Long, place: String) = ops.transaction {
            mirror.commitLocal(EntityTypes.EVENT, id, mapOf(
                EventFields.TITLE to FieldValue.Text("OTFC U7s v Hilltop"), EventFields.START_AT to FieldValue.Int64(start),
                EventFields.END_AT to FieldValue.Int64(start + hour), EventFields.ALL_DAY to FieldValue.Bool(false),
                EventFields.PROVIDER to FieldValue.Text("google"), EventFields.ACCOUNT to FieldValue.Text("meka@gmail.com"),
                EventFields.CALENDAR to FieldValue.Text("Personal"), EventFields.LOCATION to FieldValue.Text(place),
            )).forEach { ops.append(it) }
        }

        val status get() = store.accounts("home").single { it.provider == TravelRules.PROVIDER }.status

        /** The server's loop for [minutes], a look every minute. */
        fun run(minutes: Int) = repeat(minutes) { server.syncAll(); now += 60_000L }
    }

    private val drive25 = 200 to """{"routes":[{"duration":"1500s"}]}"""

    @Test
    fun aGroundGoogleCannotPlaceWaitsAndNeverUsesUpTheDaysLookups() {
        for (unplaced in listOf(404 to "{}", 200 to "{}")) {
            now = at(thu, 0, 5)
            val w = World { place -> if (place == "Ground to be confirmed") unplaced else drive25 }
            w.fixture("ev1", at(thu + 2, 10), "Ground to be confirmed")
            w.run(6 * 60)
            // Half an hour, an hour, three hours: asked at 00:05, 00:35, 01:35 and 04:35, not every minute.
            assertEquals(4, w.asked.size)
            // Google works; only this ground is unknown, so the feed isn't in trouble, and the report says why it waits.
            assertEquals("ok", w.status)
            val line = w.server.travelReport("home")
            val why = if (unplaced.first == 404) "routes 404" else "no route"
            assertTrue(line.endsWith("0 drives kept · 5 of 40 lookups today · 1 waiting to be asked again ($why)"), line)
            assertFalse("confirmed" in line)

            // A fixture added later that day still gets its drive at the next look.
            w.fixture("ev2", at(thu + 3, 11), "Wexley Rec")
            w.run(11)
            assertEquals(1, w.asked.count { it == "Wexley Rec" })

            // The place is corrected: asked at once, and nothing waits any more.
            w.fixture("ev1", at(thu + 2, 10), "Bury Field, Lindenbrook")
            w.run(11)
            assertEquals(1, w.asked.count { it == "Bury Field, Lindenbrook" })
            assertFalse("waiting" in w.server.travelReport("home"))
        }
    }

    @Test
    fun threeGroundsGoogleCannotPlaceNeverHoldUpTheNextFixture() {
        val w = World { place -> if (place.startsWith("Unknown")) 404 to "{}" else drive25 }
        repeat(3) { w.fixture("ev$it", at(thu + 2, 9 + it), "Unknown ground $it") }
        w.fixture("ev9", at(thu + 3, 11), "Wexley Rec")
        w.run(11)
        assertEquals(1, w.asked.count { it == "Wexley Rec" })
    }

    @Test
    fun anOutageAtGoogleShowsAsTroubleUntilALookupWorks() {
        now = at(thu, 12)
        var down = true
        val w = World { if (down) 503 to "{}" else drive25 }
        w.fixture("ev1", at(thu + 2, 10), "Bury Field, Lindenbrook")
        w.run(29)
        assertEquals(1, w.asked.size)
        assertEquals("error", w.status)
        down = false
        w.run(3)
        assertEquals(2, w.asked.size)
        assertEquals("ok", w.status)
        assertFalse("waiting" in w.server.travelReport("home"))
    }
}
