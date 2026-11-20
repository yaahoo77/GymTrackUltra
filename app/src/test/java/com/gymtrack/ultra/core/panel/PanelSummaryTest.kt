package com.gymtrack.ultra.core.panel

import com.gymtrack.ultra.domain.model.LoggedSet
import com.gymtrack.ultra.domain.model.PlanDay
import com.gymtrack.ultra.domain.model.ProgressSnapshot
import com.gymtrack.ultra.domain.model.SessionSummary
import com.gymtrack.ultra.domain.model.TrackingType
import com.gymtrack.ultra.domain.model.UserSettings
import com.gymtrack.ultra.domain.nutrition.FoodEntry
import com.gymtrack.ultra.domain.progression.LevelSystem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class PanelSummaryTest {

    private val zone = ZoneOffset.UTC
    private val plan = listOf(
        PlanDay(1, "A", "FBW A", DayOfWeek.MONDAY, 0, emptyList()),
        PlanDay(2, "B", "FBW B", DayOfWeek.WEDNESDAY, 1, emptyList()),
        PlanDay(3, "C", "FBW C", DayOfWeek.FRIDAY, 2, emptyList()),
    )
    private val monday = LocalDate.of(2026, 11, 16)

    private fun at(date: LocalDate, hour: Int, minute: Int = 0): Instant = date.atTime(hour, minute).toInstant(ZoneOffset.UTC)

    private fun set(sessionId: Long, kg: Double?, reps: Int?) = LoggedSet(
        sessionId = sessionId, sessionStart = at(monday, 17), planDayId = 1, exerciseId = "leg_press",
        tracking = TrackingType.REPS, setIndex = 0, targetSets = 3, targetMin = 8, targetMax = 12,
        weightKg = kg, reps = reps, durationSeconds = null,
    )

    /** Pola, które Panel przyjmuje (server/src/sources.ts → fitnessSummary). */
    private val allowedTop = setOf(
        "streak", "workoutsThisWeek", "weeklyTarget", "level", "levelProgress", "rank",
        "lastWorkout", "nextWorkout", "protein", "updatedAt",
    )

    private fun parse(s: PanelSummary): JsonObject = Json.parseToJsonElement(PanelJson.encode(s)).jsonObject

    @Test
    fun `after a monday workout the summary matches what Start shows`() {
        val session = SessionSummary(10, 1, "FBW A", at(monday, 17), at(monday, 18, 2), true, 120)
        val progress = ProgressSnapshot.Empty.copy(
            totalXp = 450,
            level = LevelSystem.progressFor(450),
            completedSessions = listOf(session),
        )
        val food = listOf(
            FoodEntry(1, monday, "Skyr", 20, at(monday, 9)),
            FoodEntry(2, monday, "Kurczak", 45, at(monday, 13)),
            FoodEntry(3, monday.minusDays(1), "Wczoraj", 99, at(monday.minusDays(1), 13)),
        )
        val sets = listOf(set(10, 100.0, 10), set(10, 102.5, 8), set(10, null, 12), set(99, 500.0, 10))
        val settings = UserSettings(bodyWeightKg = 75.0)

        val s = PanelSummaryBuilder.build(plan, progress, settings, food, sets, at(monday, 18, 30), zone)

        assertEquals(1, s.workoutsThisWeek)
        assertEquals(3, s.weeklyTarget)
        assertEquals(LevelSystem.progressFor(450).level, s.level)
        assertTrue(s.levelProgress!! in 0.0..1.0)
        assertEquals(LevelSystem.progressFor(450).rank.label, s.rank)
        assertEquals("FBW A", s.lastWorkout?.name)
        assertEquals(at(monday, 18, 2), s.lastWorkout?.at)
        assertEquals(62, s.lastWorkout?.durationMin)
        assertEquals(1820.0, s.lastWorkout?.volumeKg!!, 0.001) // 100×10 + 102,5×8, bez serii innych treningów
        assertEquals("FBW B, w środę", s.nextWorkout)
        assertEquals(65, s.protein?.eatenG) // tylko dzisiejsze wpisy
        assertEquals(120, s.protein?.goalG) // 75 kg × 1,6 g/kg
    }

    @Test
    fun `json has exactly the fields and types Panel accepts`() {
        val session = SessionSummary(10, 1, "FBW A", at(monday, 17), at(monday, 18), true, 120)
        val progress = ProgressSnapshot.Empty.copy(level = LevelSystem.progressFor(450), completedSessions = listOf(session))
        val s = PanelSummaryBuilder.build(plan, progress, UserSettings(bodyWeightKg = 80.0), emptyList(), listOf(set(10, 50.0, 10)), at(monday, 19), zone)
        val json = parse(s)

        assertTrue(allowedTop.containsAll(json.keys))
        assertEquals(setOf("name", "at", "durationMin", "volumeKg"), json["lastWorkout"]!!.jsonObject.keys)
        assertEquals(setOf("eatenG", "goalG"), json["protein"]!!.jsonObject.keys)
        assertEquals(0, json["protein"]!!.jsonObject["eatenG"]!!.jsonPrimitive.int)
        assertEquals("2026-11-16T19:00:00Z", json["updatedAt"]!!.jsonPrimitive.content)
        assertEquals("2026-11-16T18:00:00Z", json["lastWorkout"]!!.jsonObject["at"]!!.jsonPrimitive.content)
        assertEquals(500.0, json["lastWorkout"]!!.jsonObject["volumeKg"]!!.jsonPrimitive.double, 0.001)
        assertTrue(json["streak"]!!.jsonPrimitive.int >= 0)
        assertFalse(json["levelProgress"]!!.jsonPrimitive.isString)
    }

    @Test
    fun `nothing yet - optional fields are left out`() {
        val s = PanelSummaryBuilder.build(emptyList(), ProgressSnapshot.Empty, UserSettings(proteinTracking = false), emptyList(), emptyList(), at(monday, 8), zone)
        val json = parse(s)
        assertNull(s.weeklyTarget)
        assertNull(s.lastWorkout)
        assertNull(s.nextWorkout)
        assertNull(s.protein)
        assertFalse("weeklyTarget" in json)
        assertFalse("lastWorkout" in json)
        assertFalse("protein" in json)
        assertEquals(0, json["streak"]!!.jsonPrimitive.int)
        assertEquals(0, json["workoutsThisWeek"]!!.jsonPrimitive.int)
    }

    @Test
    fun `next workout - after today's is done it points to the next planned day`() {
        val tuePlan = plan + PlanDay(4, "D", "Cardio", DayOfWeek.TUESDAY, 3, emptyList())
        val session = SessionSummary(10, 1, "FBW A", at(monday, 17), at(monday, 18), true, 120)
        val progress = ProgressSnapshot.Empty.copy(completedSessions = listOf(session))
        val s = PanelSummaryBuilder.build(tuePlan, progress, UserSettings(), emptyList(), emptyList(), at(monday, 20), zone)
        assertEquals("Cardio, jutro", s.nextWorkout)
        val wed = PanelSummaryBuilder.build(plan, ProgressSnapshot.Empty, UserSettings(), emptyList(), emptyList(), at(monday.plusDays(2), 8), zone)
        assertEquals("FBW B (dziś)", wed.nextWorkout)
    }

    @Test
    fun `limits from Panel are respected`() {
        val longTitle = "X".repeat(200)
        val session = SessionSummary(10, 1, longTitle, at(monday, 1), at(monday, 1).plusSeconds(3 * 86_400), true, 0)
        val bigPlan = (1..20).map { PlanDay(it.toLong(), "D$it", "Dzień $it", DayOfWeek.MONDAY, it, emptyList()) }
        val progress = ProgressSnapshot.Empty.copy(completedSessions = listOf(session))
        val food = listOf(FoodEntry(1, monday, "Dużo", 5000, at(monday, 9)))
        val s = PanelSummaryBuilder.build(bigPlan, progress, UserSettings(manualProteinTarget = 150), food, emptyList(), at(monday, 20), zone)
        assertNull(s.weeklyTarget) // 20 dni planu > 14
        assertEquals(80, s.lastWorkout!!.name.length)
        assertEquals(1440, s.lastWorkout!!.durationMin)
        assertNull(s.lastWorkout!!.volumeKg)
        assertEquals(2000, s.protein!!.eatenG)
        assertNotNull(s.rank)
        assertTrue(s.rank!!.length <= 40)
    }
}

class PanelConnectionTest {

    @Test
    fun `address is normalised to https base`() {
        assertEquals("https://panel.tail1234.ts.net", PanelUrl.normalize("panel.tail1234.ts.net"))
        assertEquals("https://panel.tail1234.ts.net", PanelUrl.normalize(" https://Panel.tail1234.ts.net/ "))
        assertEquals("https://panel.tail1234.ts.net", PanelUrl.normalize("https://panel.tail1234.ts.net/api/ingest/gymtrack"))
        assertEquals("https://host:8443/sub", PanelUrl.normalize("https://host:8443/sub/"))
        assertEquals("https://panel.x.ts.net/api/ingest/gymtrack", PanelUrl.ingestUrl("https://panel.x.ts.net"))
    }

    @Test
    fun `insecure or odd addresses are refused`() {
        assertNull(PanelUrl.normalize("http://panel.tail1234.ts.net"))
        assertNull(PanelUrl.normalize("ftp://panel"))
        assertNull(PanelUrl.normalize("https://user:pass@panel.ts.net"))
        assertNull(PanelUrl.normalize("https://panel.ts.net/?x=1"))
        assertNull(PanelUrl.normalize("pan el"))
        assertNull(PanelUrl.normalize(""))
    }

    @Test
    fun `device token format`() {
        assertEquals("pk_gymtrack_AbC-123_xyzAbC-123_xyz", PanelToken.normalize("  pk_gymtrack_AbC-123_xyzAbC-123_xyz "))
        assertNull(PanelToken.normalize("pk_short"))
        assertNull(PanelToken.normalize("Bearer pk_gymtrack_AbC-123_xyzAbC-123_xyz"))
        assertNull(PanelToken.normalize("hasło123"))
    }

    @Test
    fun `panel error body is reduced to its message`() {
        assertEquals("Nieprawidłowy token urządzenia", errorMessage("""{"error":"Nieprawidłowy token urządzenia"}"""))
        assertEquals("brak opisu", errorMessage(null))
        assertEquals("plain", errorMessage("plain"))
    }

    @Test
    fun `messages explain what to do`() {
        assertTrue(PanelSendResult.Rejected(401, "x", retry = false).describe().contains("token"))
        assertTrue(PanelSendResult.Failed("UnknownHostException").describe().contains("ponownie"))
    }
}
